package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.math.BigDecimal
import java.util.UUID

data class StockCountLineReasonResponseDto(
    val id: UUID,
    val stockMovementReasonId: UUID,
    val userProvidedQuantity: BigDecimal,
    val unitId: UUID,
    val storageUnitsPerUserProvidedUnit: Long,
    val storageQuantity: BigDecimal,
    val surplusCost: BigDecimal?
)
