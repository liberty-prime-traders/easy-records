package app.myliberty.easy_records.locations.business.retail.stock

import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoConsumptionRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoTakePlanner
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.PlannedTake
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import java.math.BigDecimal
import java.util.UUID

object FifoStockConsumer {

    fun groupInFifoOrder(stockEntries: List<StockEntryEntity>): Map<UUID, List<StockEntryEntity>> =
        stockEntries
            .groupBy { it.locationProductId }
            .mapValues { (_, stockEntriesForProduct) -> stockEntriesForProduct.sortedWith(stockEntryFifoComparator) }

    fun consume(
        fifoConsumptionRequest: FifoConsumptionRequest,
        fifoEntries: List<StockEntryEntity>,
        startingBalance: BigDecimal,
        quantityBreakdown: QuantityBreakdown,
        productLabel: String
    ): FifoConsumptionResult {
        val plannedTakes = FifoTakePlanner.planTakes(
            fifoEntries.map { it.toFifoLayer() },
            fifoConsumptionRequest.storageQuantity
        )
        throwIfNotFulfilled(fifoConsumptionRequest, plannedTakes, quantityBreakdown, productLabel)
        return applyTakes(fifoConsumptionRequest, plannedTakes, fifoEntries, startingBalance, quantityBreakdown)
    }

    fun applyTakes(
        fifoConsumptionRequest: FifoConsumptionRequest,
        plannedTakes: List<PlannedTake>,
        fifoEntries: List<StockEntryEntity>,
        startingBalance: BigDecimal,
        quantityBreakdown: QuantityBreakdown
    ): FifoConsumptionResult {
        val fifoEntriesById = fifoEntries.associateBy { it.requiredId() }
        var runningBalance = ExactQuantity.ofStorage(startingBalance)
        var consumedCost = BigDecimal.ZERO
        val touchedEntries = mutableListOf<StockEntryEntity>()
        val movements = mutableListOf<StockMovementEntity>()
        plannedTakes.forEach { plannedTake ->
            val stockEntry = fifoEntriesById.getValue(plannedTake.stockEntryId)
            stockEntry.storageQuantityRemaining =
                (ExactQuantity.ofStorage(stockEntry.storageQuantityRemaining) - plannedTake.storageQuantity).toStorageQuantity()
            stockEntry.costRemaining = stockEntry.costRemaining.subtract(plannedTake.movedCost)
            touchedEntries.add(stockEntry)
            runningBalance -= plannedTake.storageQuantity
            movements.add(
                StockMovementCreator.create(
                    stockEntryId = stockEntry.requiredId(),
                    locationProductId = fifoConsumptionRequest.locationProductId,
                    movementType = fifoConsumptionRequest.movementType,
                    storageMoved = plannedTake.storageQuantity,
                    balanceAfterMovement = runningBalance,
                    movedCost = plannedTake.movedCost,
                    wholeLineQuantityText = fifoConsumptionRequest.wholeLineQuantityText
                        ?: quantityBreakdown.renderUserProvided(
                            fifoConsumptionRequest.userProvidedQuantity,
                            fifoConsumptionRequest.unitId
                        ),
                    documentReference = fifoConsumptionRequest.documentReference,
                    detailReference = fifoConsumptionRequest.detailReference,
                    unitId = fifoConsumptionRequest.unitId,
                    storageUnitsPerUserProvidedUnit = fifoConsumptionRequest.storageUnitsPerUserProvidedUnit,
                    quantityBreakdown = quantityBreakdown,
                    adjustmentDetails = fifoConsumptionRequest.adjustmentDetails,
                    context = fifoConsumptionRequest.context,
                    stockRevisionReference = fifoConsumptionRequest.stockRevisionReference,
                )
            )
            consumedCost = consumedCost.add(plannedTake.movedCost)
        }
        return FifoConsumptionResult(movements, touchedEntries, consumedCost, runningBalance.toStorageQuantity())
    }

    fun restore(
        netStockDraws: List<NetStockDraw>,
        stockEntriesById: Map<UUID, StockEntryEntity>,
        startingBalance: BigDecimal,
        quantityBreakdown: QuantityBreakdown,
        reversalType: MovementType
    ): FifoRestorationResult {
        var runningBalance = ExactQuantity.ofStorage(startingBalance)
        val touchedEntries = mutableListOf<StockEntryEntity>()
        val reversalMovements = mutableListOf<StockMovementEntity>()
        netStockDraws.forEach { netStockDraw ->
            val stockEntry = stockEntriesById.getValue(netStockDraw.stockEntryId)
            val restoredQuantity = ExactQuantity.ofStorage(netStockDraw.storageMovedQuantity)
            stockEntry.storageQuantityRemaining = (ExactQuantity.ofStorage(stockEntry.storageQuantityRemaining) + restoredQuantity).toStorageQuantity()
            stockEntry.costRemaining = stockEntry.costRemaining.add(netStockDraw.movedCost)
            touchedEntries.add(stockEntry)
            runningBalance += restoredQuantity
            reversalMovements.add(
                StockMovementCreator.create(
                    stockEntryId = netStockDraw.stockEntryId,
                    locationProductId = netStockDraw.locationProductId,
                    movementType = reversalType,
                    storageMoved = restoredQuantity,
                    balanceAfterMovement = runningBalance,
                    movedCost = netStockDraw.movedCost,
                    wholeLineQuantityText = netStockDraw.wholeLineQuantityText,
                    documentReference = netStockDraw.documentReference,
                    detailReference = netStockDraw.detailReference,
                    unitId = netStockDraw.unitId,
                    storageUnitsPerUserProvidedUnit = netStockDraw.storageUnitsPerUserProvidedUnit,
                    quantityBreakdown = quantityBreakdown,
                )
            )
        }
        return FifoRestorationResult(reversalMovements, touchedEntries, runningBalance.toStorageQuantity())
    }

    private fun throwIfNotFulfilled(
        fifoConsumptionRequest: FifoConsumptionRequest,
        plannedTakes: List<PlannedTake>,
        quantityBreakdown: QuantityBreakdown,
        productLabel: String
    ) {
        val availableQuantity = plannedTakes.fold(ExactQuantity.ZERO) { sum, plannedTake -> sum + plannedTake.storageQuantity }
        if (availableQuantity >= fifoConsumptionRequest.storageQuantity) return
        throw LibertyGenericException(
            "Insufficient stock for $productLabel. Available: ${quantityBreakdown.render(availableQuantity)}, " +
                "Requested: ${quantityBreakdown.render(fifoConsumptionRequest.storageQuantity)}"
        )
    }
}
