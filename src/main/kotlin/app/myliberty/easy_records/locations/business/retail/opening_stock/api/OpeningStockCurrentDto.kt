package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import java.math.BigDecimal
import java.util.UUID

data class OpeningStockCurrentDto(
    val openingStockId: UUID,
    val breakdown: String,
    val totalCost: BigDecimal,
)
