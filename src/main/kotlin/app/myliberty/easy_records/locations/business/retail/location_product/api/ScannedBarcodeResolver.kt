package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.util.enums.EsrPermission
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ScannedBarcodeResolver(
    private val productBarcodeDataFetcher: ProductBarcodeDataFetcher,
    private val locationProductDataFetcher: LocationProductDataFetcher,
) {

    fun resolveAll(barcodeValues: Collection<String>): Map<String, ScannedBarcodeResolution> {
        val distinctBarcodeValues = barcodeValues.toSet()
        if (distinctBarcodeValues.size > MAX_BARCODES_PER_RESOLUTION) {
            throw LibertyGenericException(String.format(TOO_MANY_BARCODES, MAX_BARCODES_PER_RESOLUTION))
        }
        val formatFailuresByBarcodeValue = distinctBarcodeValues.associateWith { barcodeValue ->
            productBarcodeDataFetcher.formatFailureOf(barcodeValue)
        }
        val wellFormedBarcodeValues = distinctBarcodeValues.filter { formatFailuresByBarcodeValue[it] == null }
        val orgProductIdsByBarcodeValue = if (wellFormedBarcodeValues.isEmpty()) {
            emptyMap()
        } else {
            productBarcodeDataFetcher.findActiveOwningProductIds(wellFormedBarcodeValues)
        }
        val locationProductIdsByOrgProductId = locationProductIdsOf(orgProductIdsByBarcodeValue.values.distinct())
        val inactiveLocationProductIds = locationProductDataFetcher.findInactiveIds(
            locationProductIdsByOrgProductId.values.toSet()
        )
        val canRegisterBarcode by lazy { SessionContextProvider.hasPermission(EsrPermission.REGISTER_NEW_BARCODE) }

        return distinctBarcodeValues.associateWith { barcodeValue ->
            val formatFailure = formatFailuresByBarcodeValue[barcodeValue]
            val orgProductId = orgProductIdsByBarcodeValue[barcodeValue]
            val locationProductId = orgProductId?.let { locationProductIdsByOrgProductId[it] }
            when {
                formatFailure != null -> ScannedBarcodeResolution.InvalidFormat(formatFailure)
                orgProductId == null -> ScannedBarcodeResolution.NotRegistered(canRegisterBarcode)
                locationProductId == null || locationProductId in inactiveLocationProductIds ->
                    ScannedBarcodeResolution.NotActiveAtLocation
                else -> ScannedBarcodeResolution.Found(locationProductId)
            }
        }
    }

    private fun locationProductIdsOf(orgProductIds: List<UUID>): Map<UUID, UUID> {
        if (orgProductIds.isEmpty()) return emptyMap()
        return locationProductDataFetcher.findIdentitiesByOrgProductIds(orgProductIds)
            .mapValues { (_, locationProductIdentityDto) -> locationProductIdentityDto.locationProductId }
    }

    companion object {
        const val BARCODE_NOT_REGISTERED = "Barcode %s is not registered to any product"
        const val MAX_BARCODES_PER_RESOLUTION = 100
        const val TOO_MANY_BARCODES = "At most %d different barcodes can be scanned in one request"
    }
}
