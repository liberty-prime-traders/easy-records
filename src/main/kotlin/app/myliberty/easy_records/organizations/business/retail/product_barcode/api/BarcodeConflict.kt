package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import java.util.UUID

data class BarcodeConflict(
    val barcodeValue: String,
    val owningProductId: UUID,
    val owningProductName: String,
    val owningProductReference: String
)
