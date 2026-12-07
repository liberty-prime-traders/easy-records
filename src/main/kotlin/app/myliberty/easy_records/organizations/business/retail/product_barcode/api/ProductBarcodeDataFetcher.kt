package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeFormatRules
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeRepository
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductBarcodeDataFetcher(private val productBarcodeRepository: ProductBarcodeRepository) {

    fun formatFailureOf(barcodeValue: String): String? = ProductBarcodeFormatRules.formatFailure(barcodeValue)

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findActiveOwningProductId(barcodeValue: String): UUID? =
        productBarcodeRepository.findActiveByBarcodeValue(barcodeValue)?.orgProductId

    // Null when no barcode is searched; an empty set when none of the searched barcodes has an owner
    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findOwnersOfSearchedBarcodes(searchedBarcodeValues: List<String>): Set<UUID>? {
        if (searchedBarcodeValues.isEmpty()) return null
        return productBarcodeRepository.findActiveByBarcodeValueIn(searchedBarcodeValues).map { productBarcodeEntity ->
            productBarcodeEntity.orgProductId
        }.toSet()
    }
}
