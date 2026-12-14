package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import app.myliberty.easy_records.util.enums.HasCode
import app.myliberty.easy_records.util.exceptions.LibertyGenericException

enum class BarcodeType(override val code: String, val digitCount: Int) : HasCode {
    EAN_8("EAN08", 8),
    UPC_A("UPC12", 12),
    EAN_13("EAN13", 13),
    GTIN_14("GTN14", 14);

    companion object {
        fun forBarcodeValue(barcodeValue: String): BarcodeType? =
            entries.firstOrNull { it.digitCount == barcodeValue.length }

        fun requiredForBarcodeValue(barcodeValue: String): BarcodeType =
            forBarcodeValue(barcodeValue)
                ?: throw LibertyGenericException("No barcode type has ${barcodeValue.length} digits")
    }
}
