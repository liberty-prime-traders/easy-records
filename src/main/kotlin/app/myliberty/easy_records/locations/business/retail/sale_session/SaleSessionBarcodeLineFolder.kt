package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.UnregisteredBarcode
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.enums.EsrPermission
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class SaleSessionBarcodeLineFolder(
    private val productBarcodeDataFetcher: ProductBarcodeDataFetcher,
    private val locationProductDataFetcher: LocationProductDataFetcher,
) {

    fun fold(saleSession: SaleSession, lineRequestDto: SaleSessionLineRequestDto): SaleSessionLineRequestDto {
        val rawBarcodeValue = lineRequestDto.barcodeToAddOrIncrement ?: return lineRequestDto
        val locationProductId = scannedLocationProductId(StringUtils.normalize(rawBarcodeValue))
        val requestWithoutBarcode = lineRequestDto.copy(barcodeToAddOrIncrement = null)

        // A line removed in the same request stays removed, and the scan starts a fresh line
        val removedLineKeys = lineRequestDto.removals.map { removedIdentity -> removedIdentity.key() }.toSet()
        val scannedProductLine = saleSession.saleLines.firstOrNull { saleSessionLine ->
            saleSessionLine.locationProductId == locationProductId && saleSessionLine.identity.key() !in removedLineKeys
        }
        if (scannedProductLine != null) {
            val pendingUpdate = lineRequestDto.updates.firstOrNull { lineUpdateDto ->
                lineUpdateDto.identity.key() == scannedProductLine.identity.key()
            }
            if (pendingUpdate != null) {
                val incrementedUpdate = pendingUpdate.copy(
                    userProvidedQuantity = plusOne(pendingUpdate.userProvidedQuantity)
                )
                return requestWithoutBarcode.copy(
                    updates = lineRequestDto.updates.map { lineUpdateDto ->
                        if (lineUpdateDto === pendingUpdate) incrementedUpdate else lineUpdateDto
                    }
                )
            }
            val lineIncrement = SaleSessionLineUpdateDto(
                identity = scannedProductLine.identity,
                userProvidedQuantity = PositiveUserProvidedQuantity.of(
                    scannedProductLine.userProvidedQuantity + BigDecimal.ONE
                ),
                unitId = scannedProductLine.unitId,
            )
            return requestWithoutBarcode.copy(updates = lineRequestDto.updates + lineIncrement)
        }

        val pendingAddition = lineRequestDto.additions.firstOrNull { lineAddDto ->
            lineAddDto.locationProductId == locationProductId
        }
        if (pendingAddition != null) {
            val incrementedAddition = pendingAddition.copy(
                userProvidedQuantity = plusOne(pendingAddition.userProvidedQuantity)
            )
            return requestWithoutBarcode.copy(
                additions = lineRequestDto.additions.map { lineAddDto ->
                    if (lineAddDto === pendingAddition) incrementedAddition else lineAddDto
                }
            )
        }
        val newLine = SaleSessionLineAddDto(locationProductId, PositiveUserProvidedQuantity.of(BigDecimal.ONE))
        return requestWithoutBarcode.copy(additions = lineRequestDto.additions + newLine)
    }

    private fun scannedLocationProductId(barcodeValue: String): UUID {
        productBarcodeDataFetcher.formatFailureOf(barcodeValue)?.let { formatFailure ->
            throw SaleFailure(SaleFailureCode.Line.BARCODE_INVALID, formatFailure)
        }
        val orgProductId = productBarcodeDataFetcher.findActiveOwningProductId(barcodeValue)
            ?: throw SaleFailure(
                SaleFailureCode.Line.BARCODE_NOT_REGISTERED,
                String.format(BARCODE_NOT_REGISTERED, barcodeValue),
                payload = UnregisteredBarcode(
                    barcodeValue,
                    canRegisterBarcode = SessionContextProvider.hasPermission(EsrPermission.REGISTER_NEW_BARCODE),
                ),
            )
        val locationProductId = locationProductDataFetcher
            .findIdentitiesByOrgProductIds(listOf(orgProductId))[orgProductId]
            ?.locationProductId
        if (locationProductId == null || isInactive(locationProductId)) {
            throw SaleFailure(
                SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION,
                String.format(BARCODE_PRODUCT_NOT_AT_LOCATION, barcodeValue),
            )
        }
        return locationProductId
    }

    private fun isInactive(locationProductId: UUID): Boolean =
        locationProductId in locationProductDataFetcher.findInactiveIds(setOf(locationProductId))

    private fun plusOne(positiveUserProvidedQuantity: PositiveUserProvidedQuantity): PositiveUserProvidedQuantity =
        PositiveUserProvidedQuantity.of(positiveUserProvidedQuantity.toBigDecimal() + BigDecimal.ONE)

    companion object {
        const val BARCODE_NOT_REGISTERED = "Barcode %s is not registered to any product"
        const val BARCODE_PRODUCT_NOT_AT_LOCATION = "The product with barcode %s is not sold at this location"
    }
}
