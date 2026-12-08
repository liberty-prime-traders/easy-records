package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeFormatRules
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeRepository
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductBarcodeDataFetcher(
    private val productBarcodeRepository: ProductBarcodeRepository,
    private val moduleGuard: ModuleGuard,
) {

    fun formatFailureOf(barcodeValue: String): String? = ProductBarcodeFormatRules.formatFailure(barcodeValue)

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findActiveOwningProductIds(barcodeValues: Collection<String>): Map<String, UUID> {
        if (barcodeValues.isEmpty()) return emptyMap()
        return productBarcodeRepository.findActiveByBarcodeValueIn(barcodeValues).associate { productBarcodeEntity ->
            productBarcodeEntity.barcodeValue to productBarcodeEntity.orgProductId
        }
    }

    // Null when no barcode is searched; an empty set when none of the searched barcodes has an owner
    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findOwnersOfSearchedBarcodes(searchedBarcodeValues: List<String>): Set<UUID>? {
        if (searchedBarcodeValues.isEmpty()) return null
        moduleGuard.requireGranted(Module.BARCODE_SCANNING)
        return productBarcodeRepository.findActiveByBarcodeValueIn(searchedBarcodeValues).map { productBarcodeEntity ->
            productBarcodeEntity.orgProductId
        }.toSet()
    }
}
