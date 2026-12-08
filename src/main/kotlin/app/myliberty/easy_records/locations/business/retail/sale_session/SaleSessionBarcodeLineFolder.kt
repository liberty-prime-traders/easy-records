package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolution
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolver
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class SaleSessionBarcodeLineFolder(
    private val scannedBarcodeResolver: ScannedBarcodeResolver,
    private val moduleGuard: ModuleGuard,
) {

    fun fold(saleSession: SaleSession, lineRequestDto: SaleSessionLineRequestDto): FoldedScans {
        if (lineRequestDto.barcodesToAddOrIncrement.isEmpty()) {
            return FoldedScans(lineRequestDto, emptyList())
        }
        moduleGuard.requireGranted(Module.BARCODE_SCANNING)
        val scannedBarcodeValues = lineRequestDto.barcodesToAddOrIncrement.map { StringUtils.normalize(it) }
        val resolutionsByBarcodeValue = scannedBarcodeResolver.resolveAll(scannedBarcodeValues)
        val locationProductIdsByBarcodeValue = resolutionsByBarcodeValue.mapNotNull { (barcodeValue, resolution) ->
            (resolution as? ScannedBarcodeResolution.Found)?.let { barcodeValue to it.locationProductId }
        }.toMap()
        val requestWithoutBarcodes = lineRequestDto.copy(barcodesToAddOrIncrement = emptyList())
        val foldedRequest = scannedBarcodeValues.fold(requestWithoutBarcodes) { requestSoFar, barcodeValue ->
            locationProductIdsByBarcodeValue[barcodeValue]
                ?.let { locationProductId -> foldScan(saleSession, requestSoFar, locationProductId) }
                ?: requestSoFar
        }
        return FoldedScans(foldedRequest, refusedScansOf(scannedBarcodeValues.distinct(), resolutionsByBarcodeValue))
    }

    private fun foldScan(
        saleSession: SaleSession,
        lineRequestDto: SaleSessionLineRequestDto,
        locationProductId: UUID,
    ): SaleSessionLineRequestDto {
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
                return lineRequestDto.copy(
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
            return lineRequestDto.copy(updates = lineRequestDto.updates + lineIncrement)
        }

        val pendingAddition = lineRequestDto.additions.firstOrNull { lineAddDto ->
            lineAddDto.locationProductId == locationProductId
        }
        if (pendingAddition != null) {
            val incrementedAddition = pendingAddition.copy(
                userProvidedQuantity = plusOne(pendingAddition.userProvidedQuantity)
            )
            return lineRequestDto.copy(
                additions = lineRequestDto.additions.map { lineAddDto ->
                    if (lineAddDto === pendingAddition) incrementedAddition else lineAddDto
                }
            )
        }
        val newLine = SaleSessionLineAddDto(locationProductId, PositiveUserProvidedQuantity.of(BigDecimal.ONE))
        return lineRequestDto.copy(additions = lineRequestDto.additions + newLine)
    }

    private fun refusedScansOf(
        distinctBarcodeValues: List<String>,
        resolutionsByBarcodeValue: Map<String, ScannedBarcodeResolution>,
    ): List<RefusedScan> =
        distinctBarcodeValues.mapNotNull { barcodeValue ->
            val scannedBarcodeResolution = resolutionsByBarcodeValue.getValue(barcodeValue)
            scannedBarcodeResolution.refusalOf(barcodeValue, BARCODE_PRODUCT_NOT_AT_LOCATION)
                ?.let { refusedBarcodeDto -> RefusedScan(failureCodeOf(scannedBarcodeResolution), refusedBarcodeDto) }
        }

    private fun failureCodeOf(scannedBarcodeResolution: ScannedBarcodeResolution): SaleFailureCode =
        when (scannedBarcodeResolution) {
            is ScannedBarcodeResolution.InvalidFormat -> SaleFailureCode.Line.BARCODE_INVALID
            is ScannedBarcodeResolution.NotRegistered -> SaleFailureCode.Line.BARCODE_NOT_REGISTERED
            ScannedBarcodeResolution.NotActiveAtLocation -> SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION
            is ScannedBarcodeResolution.Found -> error("A found barcode is never refused")
        }

    private fun plusOne(positiveUserProvidedQuantity: PositiveUserProvidedQuantity): PositiveUserProvidedQuantity =
        PositiveUserProvidedQuantity.of(positiveUserProvidedQuantity.toBigDecimal() + BigDecimal.ONE)

    companion object {
        const val BARCODE_PRODUCT_NOT_AT_LOCATION = "The product with barcode %s is not sold at this location"
    }
}
