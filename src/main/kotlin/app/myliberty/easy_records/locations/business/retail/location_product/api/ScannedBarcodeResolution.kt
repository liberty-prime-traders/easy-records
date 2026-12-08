package app.myliberty.easy_records.locations.business.retail.location_product.api

import java.util.UUID

sealed interface ScannedBarcodeResolution {
    data class Found(val locationProductId: UUID) : ScannedBarcodeResolution
    data class InvalidFormat(val formatFailure: String) : ScannedBarcodeResolution
    data class NotRegistered(val canRegisterBarcode: Boolean) : ScannedBarcodeResolution
    data object NotActiveAtLocation : ScannedBarcodeResolution

    fun refusalOf(barcodeValue: String, notActiveAtLocationFormat: String): RefusedBarcodeDto? =
        when (this) {
            is Found -> null
            is InvalidFormat -> RefusedBarcodeDto(barcodeValue, formatFailure, canRegisterBarcode = false)
            is NotRegistered -> RefusedBarcodeDto(
                barcodeValue,
                String.format(ScannedBarcodeResolver.BARCODE_NOT_REGISTERED, barcodeValue),
                canRegisterBarcode = canRegisterBarcode,
            )
            NotActiveAtLocation -> RefusedBarcodeDto(
                barcodeValue,
                String.format(notActiveAtLocationFormat, barcodeValue),
                canRegisterBarcode = false,
            )
        }
}
