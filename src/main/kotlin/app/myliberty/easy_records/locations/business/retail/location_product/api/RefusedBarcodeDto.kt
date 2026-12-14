package app.myliberty.easy_records.locations.business.retail.location_product.api

data class RefusedBarcodeDto(
    val barcodeValue: String,
    val refusalMessage: String,
    val canRegisterBarcode: Boolean,
)
