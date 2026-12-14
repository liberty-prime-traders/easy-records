package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.util.business.MoneyDisplay
import java.util.UUID

data class LocationProductForPurchaseDto(
    val id: UUID,
    val orgProductId: UUID,
    val referenceNumber: String,
    val productName: String,
    val productGroupName: String,
    val baseUnitId: UUID,
    val lastPurchasePrice: MoneyDisplay,
)
