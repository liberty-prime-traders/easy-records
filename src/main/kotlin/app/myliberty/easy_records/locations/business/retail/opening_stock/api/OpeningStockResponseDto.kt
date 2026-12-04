package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class OpeningStockResponseDto(
    val id: UUID,
    val referenceNumber: String,
    val locationProductId: UUID,
    val productLabel: String,
    val breakdown: String,
    val totalCost: BigDecimal,
    val declaredBy: String,
    val declaredAt: OffsetDateTime
)
