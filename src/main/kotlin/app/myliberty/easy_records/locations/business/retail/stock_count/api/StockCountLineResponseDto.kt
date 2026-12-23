package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.math.BigDecimal
import java.util.UUID

data class StockCountLineResponseDto(
    val id: UUID,
    val locationProductId: UUID,
    val expectedStorageQuantity: BigDecimal?,
    val userProvidedQuantity: BigDecimal?,
    val unitId: UUID?,
    val storageUnitsPerUserProvidedUnit: Long?,
    val storageCountedQuantity: BigDecimal?,
    val reasons: List<StockCountLineReasonResponseDto>,
    val decision: StockCountUncountedDecision?,
    val fifoUnitCost: BigDecimal?,
    val fifoValueChange: BigDecimal?
)
