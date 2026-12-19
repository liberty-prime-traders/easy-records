package app.myliberty.easy_records.locations.business.retail.stock_adjustment.api

import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import app.myliberty.easy_records.locations.business.retail.stock.api.StockAdjustmentCategory
import java.util.UUID

data class StockAdjustmentCategoryDescriptor(
    val category: StockAdjustmentCategory,
    val displayName: String,
    val allowedDirections: List<StockDirection>,
    val unitCostDirections: List<StockDirection>,
    val requiresReason: Boolean,
    val requiresNote: Boolean,
    val reasons: List<StockAdjustmentReasonOption>
)

data class StockAdjustmentReasonOption(
    val id: UUID,
    val name: String,
    val allowedDirections: List<StockDirection>
)
