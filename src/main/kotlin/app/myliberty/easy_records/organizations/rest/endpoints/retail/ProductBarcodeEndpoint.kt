package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeLookupResponseDto
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeAttachDto
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeResponseDto
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeService
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.util.enums.EsrPermissionNames
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/product-barcodes")
class ProductBarcodeEndpoint(
    private val productBarcodeService: ProductBarcodeService
) {

    @GetMapping
    fun findBarcodes(@RequestParam orgProductId: UUID): List<ProductBarcodeResponseDto> =
        productBarcodeService.findBarcodesByOrgProductId(orgProductId)

    @GetMapping("lookup")
    fun lookupBarcode(@RequestParam barcodeValue: String): BarcodeLookupResponseDto =
        productBarcodeService.lookup(barcodeValue)

    @PostMapping("{orgProductId}")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REGISTER_NEW_BARCODE}')")
    fun attachBarcode(
        @PathVariable orgProductId: UUID,
        @RequestBody productBarcodeAttachDto: ProductBarcodeAttachDto
    ): ProductBarcodeResponseDto =
        productBarcodeService.attachBarcode(orgProductId, productBarcodeAttachDto)

    @PutMapping("{productBarcodeId}/expire")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.EXPIRE_REGISTERED_BARCODE}')")
    fun expireBarcode(@PathVariable productBarcodeId: UUID): ProductBarcodeResponseDto =
        productBarcodeService.expireBarcode(productBarcodeId)
}
