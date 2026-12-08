package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductForPurchaseAssembler
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductMapper
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductRepository
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class LocationProductBarcodeScanner(
    private val scannedBarcodeResolver: ScannedBarcodeResolver,
    private val locationProductRepository: LocationProductRepository,
    private val locationProductMapper: LocationProductMapper,
) {

    fun findForPurchase(rawBarcodeValues: List<String>): PurchaseBarcodeScansDto {
        val barcodeValues = rawBarcodeValues.map { StringUtils.normalize(it) }.distinct()
        val resolutionsByBarcodeValue = scannedBarcodeResolver.resolveAll(barcodeValues)
        val productsForPurchaseById = findForPurchaseByIds(
            resolutionsByBarcodeValue.values.filterIsInstance<ScannedBarcodeResolution.Found>()
                .map { foundResolution -> foundResolution.locationProductId }
        )
        val foundProducts = barcodeValues.mapNotNull { barcodeValue ->
            val foundResolution = resolutionsByBarcodeValue[barcodeValue] as? ScannedBarcodeResolution.Found
            foundResolution?.let {
                ScannedProductForPurchaseDto(barcodeValue, productsForPurchaseById.getValue(it.locationProductId))
            }
        }
        val refusedBarcodes = barcodeValues.mapNotNull { barcodeValue ->
            resolutionsByBarcodeValue.getValue(barcodeValue).refusalOf(barcodeValue, BARCODE_PRODUCT_NOT_PURCHASABLE)
        }
        return PurchaseBarcodeScansDto(foundProducts, refusedBarcodes)
    }

    private fun findForPurchaseByIds(locationProductIds: List<UUID>): Map<UUID, LocationProductForPurchaseDto> {
        if (locationProductIds.isEmpty()) return emptyMap()
        val locationProductDtos = locationProductRepository.findAllById(locationProductIds.distinct())
            .map { locationProductEntity -> locationProductMapper.toDomainDto(locationProductEntity) }
        return LocationProductForPurchaseAssembler.assemble(locationProductDtos).associateBy { it.id }
    }

    companion object {
        const val BARCODE_PRODUCT_NOT_PURCHASABLE = "The product with barcode %s is not active at this location"
    }
}
