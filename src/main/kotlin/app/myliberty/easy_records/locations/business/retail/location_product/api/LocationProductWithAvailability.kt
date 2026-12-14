package app.myliberty.easy_records.locations.business.retail.location_product.api

import java.math.BigDecimal
import java.util.UUID

data class LocationProductWithAvailability(
    val id: UUID,
    val orgProductId: UUID,
    val referenceNumber: String,
    val productName: String,
    val productGroupName: String,
    val quantityOnHand: BigDecimal,
    val quantityReserved: BigDecimal,
    val quantityAvailable: BigDecimal,
    val storageQuantityOnHand: BigDecimal,
    val storageQuantityReserved: BigDecimal,
    val storageQuantityAvailable: BigDecimal,
    val quantityOnHandBreakdown: String,
    val quantityAvailableBreakdown: String,
)
