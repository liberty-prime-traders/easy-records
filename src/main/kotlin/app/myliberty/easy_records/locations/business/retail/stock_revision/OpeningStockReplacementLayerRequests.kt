package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRequest
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import java.math.BigDecimal
import java.util.UUID

object OpeningStockReplacementLayerRequests {

    fun of(
        locationProductId: UUID,
        openingStockReferenceNumber: String,
        stockRevisionReferenceNumber: String,
        userProvidedQuantity: BigDecimal,
        unitId: UUID,
        storageUnitsPerUserProvidedUnit: Long,
        totalCost: BigDecimal,
        revisedStockEntryId: UUID,
    ): StockReplacementLayerRequest = StockReplacementLayerRequest(
        locationProductId = locationProductId,
        sourceType = StockItemSource.OPENING_STOCK,
        movementType = MovementType.OPENING_STOCK,
        documentReference = openingStockReferenceNumber,
        detailReference = stockRevisionReferenceNumber,
        stockRevisionReferenceNumber = stockRevisionReferenceNumber,
        userProvidedQuantity = userProvidedQuantity,
        unitId = unitId,
        storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
        batchCost = totalCost,
        revisedStockEntryId = revisedStockEntryId,
    )
}
