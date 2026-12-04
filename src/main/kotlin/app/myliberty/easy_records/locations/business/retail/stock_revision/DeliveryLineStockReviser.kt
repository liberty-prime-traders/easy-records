package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.delivery.api.ReplacementDeliveryLineDto
import app.myliberty.easy_records.locations.business.retail.stock.api.read.DeliveryLineStockInspector
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Component
@TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
class DeliveryLineStockReviser(
    private val deliveryLineStockInspector: DeliveryLineStockInspector,
    private val stockLayerReviser: StockLayerReviser,
) {

    fun revise(
        replacementLine: ReplacementDeliveryLineDto,
        locationProductId: UUID,
        reason: String
    ): StockRevisionOutcome {
        val stockEntryBeingRevisedId = deliveryLineStockInspector.getStockEntryId(
            replacementLine.deliveryReferenceNumber, replacementLine.revisedLineReferenceNumber
        )
        return stockLayerReviser.revise(
            StockLayerRevisionRequest(
                sourceType = StockRevisionSourceType.DELIVERY_LINE,
                sourceReferenceNumber = replacementLine.replacementLineReferenceNumber,
                locationProductId = locationProductId,
                stockEntryBeingRevisedId = stockEntryBeingRevisedId,
                reason = reason,
                stockReplacementLayerRequestFactory = { stockRevisionReferenceNumber ->
                    DeliveryReplacementLayerRequests.of(
                        locationProductId = locationProductId,
                        deliveryReferenceNumber = replacementLine.deliveryReferenceNumber,
                        replacementLineReferenceNumber = replacementLine.replacementLineReferenceNumber,
                        stockRevisionReferenceNumber = stockRevisionReferenceNumber,
                        userProvidedQuantityDelivered = replacementLine.userProvidedQuantityDelivered,
                        unitId = replacementLine.unitId,
                        storageUnitsPerUserProvidedUnit = replacementLine.storageUnitsPerUserProvidedUnit,
                        unitCost = replacementLine.unitCost,
                        revisedStockEntryId = stockEntryBeingRevisedId,
                    )
                },
            )
        )
    }
}
