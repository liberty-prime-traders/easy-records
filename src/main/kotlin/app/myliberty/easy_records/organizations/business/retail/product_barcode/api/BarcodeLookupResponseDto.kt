package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import java.util.UUID

data class BarcodeLookupResponseDto(
    val barcodeValue: String,
    val barcodeType: BarcodeType,
    val owningBarcode: ProductBarcodeResponseDto?,
    val owningProductId: UUID?,
    val canRegister: Boolean
)
