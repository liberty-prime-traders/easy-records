package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityAsEntered
import java.math.BigDecimal
import java.util.UUID

object StockEntryConsumptionTestData {

    fun consumption(
        movementType: MovementType,
        stockEntryId: UUID = UUID.randomUUID(),
        locationProductId: UUID = UUID.randomUUID(),
        unitId: UUID = UUID.randomUUID(),
        documentReference: String = "DOC1",
        detailReference: String = "DOCL1",
    ) = StockEntryConsumption(
        stockEntryId = stockEntryId,
        locationProductId = locationProductId,
        consumer = StockConsumer(StockMovementOrigin(documentReference, detailReference), movementType, null),
        quantityAsEntered = QuantityAsEntered(unitId, 1L, "whole line"),
        orderOfConsumption = OrderOfConsumption(null, null),
        netConsumedStorageQuantity = ExactQuantity.ofStorage(BigDecimal.ONE),
        netConsumedCost = BigDecimal("10.00"),
    )
}
