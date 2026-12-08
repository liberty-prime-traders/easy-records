package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import java.util.UUID

data class BarcodeConflict(
    val barcodeValue: String,
    val owningProductId: UUID,
    val owningProductName: String,
    val owningProductReference: String
) {
    val message: String
        get() = String.format(BARCODE_ALREADY_USED, barcodeValue, owningProductReference, owningProductName)

    companion object {
        const val BARCODE_ALREADY_USED = "Barcode %s is already used by %s - %s"
    }
}
