package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType

object ProductBarcodeFormatRules {

    private val allowedDigitCounts = BarcodeType.entries.map { it.digitCount }
    private val wrongLengthFailure =
        "Barcode must be ${allowedDigitCounts.dropLast(1).joinToString()} or ${allowedDigitCounts.last()} digits long"

    fun formatFailure(barcodeValue: String): String? = when {
        barcodeValue.isEmpty() -> "Barcode is required"
        !barcodeValue.all { it in '0'..'9' } -> "Barcode must contain digits only"
        BarcodeType.forBarcodeValue(barcodeValue) == null -> wrongLengthFailure
        !hasValidGs1CheckDigit(barcodeValue) -> "Barcode check digit is invalid"
        else -> null
    }

    private fun hasValidGs1CheckDigit(barcodeValue: String): Boolean {
        val payloadDigitsRightToLeft = barcodeValue.dropLast(1).reversed()
        val weightedSum = payloadDigitsRightToLeft.mapIndexed { index, digit ->
            (digit - '0') * (if (index % 2 == 0) 3 else 1)
        }.sum()
        val expectedCheckDigit = (10 - weightedSum % 10) % 10
        return barcodeValue.last() - '0' == expectedCheckDigit
    }
}
