package app.myliberty.easy_records.locations.business.retail.location_product.api

data class PurchaseBarcodeScansDto(
    val foundProducts: List<ScannedProductForPurchaseDto>,
    val refusedBarcodes: List<RefusedBarcodeDto>,
)

data class ScannedProductForPurchaseDto(
    val barcodeValue: String,
    val productForPurchase: LocationProductForPurchaseDto,
)
