package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType
import java.util.UUID

data class ProductBarcodeInsertDto(
    val orgProductId: UUID,
    val barcodeValue: String,
    val barcodeType: BarcodeType
)
