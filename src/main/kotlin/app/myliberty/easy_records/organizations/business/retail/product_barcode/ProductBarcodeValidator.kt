package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeConflict
import app.myliberty.easy_records.util.business.DisplayFormatters
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class ProductBarcodeValidator(
    private val productBarcodeRepository: ProductBarcodeRepository,
    private val organizationProductDataFetcher: OrganizationProductDataFetcher
) {

    fun validateAttach(orgProductId: UUID, barcodeValue: String, activeProductBarcodeEntity: ProductBarcodeEntity?) {
        if (!organizationProductDataFetcher.isExistingProduct(orgProductId)) {
            throw UpdatingNonExistingRecordException()
        }
        validateFormat(barcodeValue)
        requireUnowned(listOf(barcodeValue), listOfNotNull(activeProductBarcodeEntity))
    }

    fun validateNewProductBarcodes(barcodeValues: List<String>) {
        if (barcodeValues.distinct().size != barcodeValues.size) {
            throw LibertyGenericException(BARCODE_ENTERED_MORE_THAN_ONCE)
        }
        requireRegistrable(barcodeValues)
    }

    fun validateFormat(barcodeValue: String) {
        ProductBarcodeFormatRules.formatFailure(barcodeValue)?.let { throw LibertyGenericException(it) }
    }

    private fun requireRegistrable(barcodeValues: List<String>) {
        barcodeValues.forEach { barcodeValue -> validateFormat(barcodeValue) }
        requireUnowned(barcodeValues, productBarcodeRepository.findActiveByBarcodeValueIn(barcodeValues))
    }

    private fun requireUnowned(barcodeValues: List<String>, owningProductBarcodeEntities: List<ProductBarcodeEntity>) {
        if (owningProductBarcodeEntities.isEmpty()) return
        val owningProductsById = organizationProductDataFetcher.findProductReferencesById(
            owningProductBarcodeEntities.map(ProductBarcodeEntity::orgProductId).toSet()
        )
        val owningProductBarcodeEntitiesByValue =
            owningProductBarcodeEntities.associateBy(ProductBarcodeEntity::barcodeValue)
        val owningProductBarcodeEntitiesInEntryOrder =
            barcodeValues.mapNotNull { barcodeValue -> owningProductBarcodeEntitiesByValue[barcodeValue] }
        val barcodeConflicts = owningProductBarcodeEntitiesInEntryOrder.map { owningProductBarcodeEntity ->
            val owningProduct = owningProductsById.getValue(owningProductBarcodeEntity.orgProductId)
            BarcodeConflict(
                barcodeValue = owningProductBarcodeEntity.barcodeValue,
                owningProductId = owningProduct.id,
                owningProductName = owningProduct.productName,
                owningProductReference = owningProduct.referenceNumber
            )
        }
        throw LibertyGenericException(headlineOf(barcodeConflicts), payload = barcodeConflicts)
    }

    companion object {
        const val BARCODE_ENTERED_MORE_THAN_ONCE = "The same barcode was entered more than once"
        const val BARCODES_ALREADY_USED = "Already in use: %d %s"

        fun headlineOf(barcodeConflicts: List<BarcodeConflict>): String {
            val barcodeWord = DisplayFormatters.pluralize("barcode", BigDecimal(barcodeConflicts.size))
            return String.format(BARCODES_ALREADY_USED, barcodeConflicts.size, barcodeWord)
        }
    }
}
