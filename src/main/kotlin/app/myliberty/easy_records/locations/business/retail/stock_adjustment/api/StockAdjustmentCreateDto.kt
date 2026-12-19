package app.myliberty.easy_records.locations.business.retail.stock_adjustment.api

import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import com.fasterxml.jackson.annotation.JsonProperty
import app.myliberty.easy_records.locations.business.retail.stock.api.StockAdjustmentCategory
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import java.util.UUID

data class StockAdjustmentCreateDto(
    val locationProductId: UUID,
    val category: StockAdjustmentCategory,
    val direction: StockDirection? = null,
    @param:JsonProperty("quantity")
    val userProvidedQuantity: PositiveUserProvidedQuantity,
    val unitId: UUID,
    val stockMovementReasonId: UUID? = null,
    val note: String? = null,
    val unitCost: PositiveMoney? = null
) {

    fun requiredUnitCost(): PositiveMoney = unitCost ?: throw LibertyGenericException("Unit cost is required for a stock increase")
}
