package app.myliberty.easy_records.locations.business.retail.location_product

import java.math.BigDecimal
import java.util.UUID

data class LocationProductContext(
    val unitName: String?,
    val balance: BigDecimal? = null,
    val balanceBreakdown: String? = null,
    val openingStockBreakdown: String? = null,
    val openingStockId: UUID? = null,
    val openingStockTotalCost: BigDecimal? = null
)
