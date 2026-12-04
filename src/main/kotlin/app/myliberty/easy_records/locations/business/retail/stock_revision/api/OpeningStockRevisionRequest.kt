package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import com.fasterxml.jackson.annotation.JsonProperty
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import java.util.UUID

data class OpeningStockRevisionRequest(
    val openingStockId: UUID,
    @param:JsonProperty("quantity")
    val userProvidedQuantity: PositiveUserProvidedQuantity,
    val quantityUnitId: UUID,
    val unitCost: PositiveMoney,
    val costUnitId: UUID? = null,
    val reason: String,
) {
    val resolvedCostUnitId: UUID = costUnitId ?: quantityUnitId
}
