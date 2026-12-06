package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeConflict
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductBarcodeValidator(
    private val productBarcodeRepository: ProductBarcodeRepository,
    private val organizationProductDataFetcher: OrganizationProductDataFetcher
) {

    fun validateAttach(orgProductId: UUID, barcodeValue: String) {
        if (!organizationProductDataFetcher.isExistingProduct(orgProductId)) {
            throw UpdatingNonExistingRecordException()
        }
        requireRegistrable(listOf(barcodeValue))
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
        val owningProductBarcodeEntities = productBarcodeRepository.findActiveByBarcodeValueIn(barcodeValues)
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
        const val ONE_BARCODE_ALREADY_USED = "1 barcode is already used by another product."
        const val BARCODES_ALREADY_USED = "%d barcodes are already used by other products."

        fun headlineOf(barcodeConflicts: List<BarcodeConflict>): String =
            if (barcodeConflicts.size == 1) ONE_BARCODE_ALREADY_USED
            else String.format(BARCODES_ALREADY_USED, barcodeConflicts.size)
    }
}
