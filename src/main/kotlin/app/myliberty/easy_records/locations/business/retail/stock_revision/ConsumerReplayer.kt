package app.myliberty.easy_records.locations.business.retail.stock_revision

import java.math.BigDecimal
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoConsumptionRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoTakePlanner
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.PlannedTake
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.StockEntryFifoDto
import app.myliberty.easy_records.locations.business.retail.stock.api.StockMovementContexts
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.ExactQuantity

// A later consumer is planned against what the earlier ones left, so the order below matters.
object ConsumerReplayer {

    fun replay(replayRequest: ReplayRequest): ReplayResult {
        val consumptionsOnReplacedLayer = replayRequest.consumptionsOnReplacedLayer
        if (consumptionsOnReplacedLayer.isEmpty()) return ReplayResult(emptyList(), emptyList())
        StockEntryConsumption.requireOnOneLayer(consumptionsOnReplacedLayer)
        val productBeingReplayed = replayRequest.productBeingReplayed
        var availableFifoEntries = productBeingReplayed.fifoEntriesAvailableForConsumption
        val problems = mutableListOf<BlockingProblem>()
        val movementTypesOfUncoveredConsumers = mutableSetOf<MovementType>()
        val consumerReplayPlans = mutableListOf<ConsumerReplayPlan>()

        consumptionsOnReplacedLayer.sortedBy { it.orderOfConsumption }.forEach { stockEntryConsumption ->
            val availableStockLayers = availableFifoEntries.map { it.fifoLayer }
            val plannedTakes = FifoTakePlanner.planTakes(
                availableStockLayers,
                stockEntryConsumption.netConsumedStorageQuantity
            )

            val coveredQuantity = plannedTakes.fold(ExactQuantity.ZERO) { sum, plannedTake ->
                sum + plannedTake.storageQuantity
            }
            availableFifoEntries = afterTakes(availableFifoEntries, plannedTakes)
            val uncoveredQuantity = stockEntryConsumption.netConsumedStorageQuantity - coveredQuantity
            if (uncoveredQuantity > ExactQuantity.ZERO) {
                movementTypesOfUncoveredConsumers.add(stockEntryConsumption.consumer.movementType)
                problems.add(
                    uncoveredQuantityProblemOf(
                        stockEntryConsumption, coveredQuantity, productBeingReplayed, replayRequest.sourceWording
                    )
                )
                return@forEach
            }
            consumerReplayPlans.add(
                ConsumerReplayPlan(
                    fifoConsumptionRequest = fifoConsumptionRequestOf(
                        stockEntryConsumption,
                        replayRequest.stockRevisionReferenceNumber
                    ),
                    plannedTakes = plannedTakes,
                    oldCost = stockEntryConsumption.netConsumedCost,
                )
            )
        }
        val totalTakenByConsumers = consumptionsOnReplacedLayer.fold(ExactQuantity.ZERO) { sum, stockEntryConsumption ->
            sum + stockEntryConsumption.netConsumedStorageQuantity
        }
        return ReplayResult(consumerReplayPlans, problems, totalTakenByConsumers, movementTypesOfUncoveredConsumers)
    }

    private fun uncoveredQuantityProblemOf(
        stockEntryConsumption: StockEntryConsumption,
        coveredQuantity: ExactQuantity,
        productBeingReplayed: ProductBeingReplayed,
        sourceWording: RevisionSourceWording
    ): BlockingProblem {
        val quantityBreakdown = productBeingReplayed.quantityBreakdown
        val coveredText = if (coveredQuantity > ExactQuantity.ZERO) {
            "only ${quantityBreakdown.render(coveredQuantity)} of it"
        } else {
            "none of it"
        }
        return BlockingProblem(
            documentReference = stockEntryConsumption.stockMovementOrigin.requiredDocumentReference(),
            description = "${StockConsumerLabel.of(stockEntryConsumption.consumer.movementType)} that took " +
                "${quantityBreakdown.render(stockEntryConsumption.netConsumedStorageQuantity)} of " +
                "${productBeingReplayed.productName} from ${sourceWording.thisSource}.",
            effect = "After your change $coveredText could be covered."
        )
    }

    private fun afterTakes(
        fifoEntries: List<StockEntryFifoDto>,
        plannedTakes: List<PlannedTake>
    ): List<StockEntryFifoDto> {
        val plannedTakeByStockEntryId = plannedTakes.associateBy { it.stockEntryId }
        return fifoEntries.map { fifoEntry ->
            val plannedTake = plannedTakeByStockEntryId[fifoEntry.fifoLayer.stockEntryId]
            if (plannedTake == null) fifoEntry else fifoEntry.afterTake(plannedTake)
        }
    }

    private fun fifoConsumptionRequestOf(
        stockEntryConsumption: StockEntryConsumption,
        stockRevisionReferenceNumber: String
    ): FifoConsumptionRequest {
        val consumer = stockEntryConsumption.consumer
        val quantityAsEntered = stockEntryConsumption.quantityAsEntered
        val replayedQuantity = stockEntryConsumption.netConsumedStorageQuantity
        val stockMovementOrigin = stockEntryConsumption.stockMovementOrigin
        return FifoConsumptionRequest(
            locationProductId = stockEntryConsumption.locationProductId,
            storageQuantity = replayedQuantity,
            userProvidedQuantity = Decimals.Scale10.divide(
                replayedQuantity.toStorageQuantity(),
                BigDecimal(quantityAsEntered.storageUnitsPerUserProvidedUnit)
            ),
            unitId = quantityAsEntered.unitId,
            storageUnitsPerUserProvidedUnit = quantityAsEntered.storageUnitsPerUserProvidedUnit,
            movementType = consumer.movementType,
            documentReference = stockMovementOrigin.requiredDocumentReference(),
            detailReference = stockMovementOrigin.detailReference,
            adjustmentDetails = consumer.adjustmentDetails,
            wholeLineQuantityText = quantityAsEntered.userProvidedQuantityText,
            context = StockMovementContexts.replayedAfterStockRevision(stockRevisionReferenceNumber),
            stockRevisionReference = stockRevisionReferenceNumber,
        )
    }
}
