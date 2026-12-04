package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRecorder
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockRevisionCommitter
import app.myliberty.easy_records.util.business.reference_number.ReferenceNumberGenerator
import app.myliberty.easy_records.util.model.TableName
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

data class StockRevisionOutcome(
    val stockRevision: StockRevisionEntity,
    val consumerCostChanges: List<ConsumerCostChange>,
)

// The stock revision reference is drawn inside the reviser because every reset movement must carry it, so the caller
// can only describe the replacement layer once the reference exists.
fun interface StockReplacementLayerRequestFactory {
    fun create(stockRevisionReferenceNumber: String): StockReplacementLayerRequest
}

data class StockLayerRevisionRequest(
    val sourceType: StockRevisionSourceType,
    val sourceReferenceNumber: String,
    val locationProductId: UUID,
    val stockEntryBeingRevisedId: UUID,
    val reason: String,
    val stockReplacementLayerRequestFactory: StockReplacementLayerRequestFactory,
    val sourceWording: RevisionSourceWording = RevisionSourceWording.DELIVERY,
)

@Component
@TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
class StockLayerReviser(
    private val stockRevisionCommitter: StockRevisionCommitter,
    private val stockReplacementLayerRecorder: StockReplacementLayerRecorder,
    private val netConsumptionCalculator: NetConsumptionCalculator,
    private val resetPlanner: ResetPlanner,
    private val replayPlanner: ReplayPlanner,
    private val referenceNumberGenerator: ReferenceNumberGenerator,
    private val stockRevisionRepository: StockRevisionRepository,
    private val productStockBreakdownProvider: ProductStockBreakdownProvider,
) {

    fun revise(stockLayerRevisionRequest: StockLayerRevisionRequest): StockRevisionOutcome {
        val stockEntryBeingRevisedId = stockLayerRevisionRequest.stockEntryBeingRevisedId
        val quantityBreakdown = productStockBreakdownProvider
            .forLocationProduct(stockLayerRevisionRequest.locationProductId)
        val stockRevisionReferenceNumber = referenceNumberGenerator.generateSingle(TableName.STOCK_REVISION)
        val consumptionsOnRevisedLayer = netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId)
        RestatableConsumers.requireAllRestatable(consumptionsOnRevisedLayer)

        stockRevisionCommitter.commitReset(
            resetPlanner.plan(
                stockEntryBeingRevisedId,
                consumptionsOnRevisedLayer,
                stockRevisionReferenceNumber,
                quantityBreakdown
            ),
            quantityBreakdown
        )
        val replacementStockEntryId = stockReplacementLayerRecorder.record(
            stockLayerRevisionRequest.stockReplacementLayerRequestFactory.create(stockRevisionReferenceNumber)
        )
        val consumerReplayPlans = replayPlanner.planReplayForExecution(
            consumptionsOnRevisedLayer,
            stockRevisionReferenceNumber,
            quantityBreakdown,
            stockLayerRevisionRequest.sourceWording
        )
        stockRevisionCommitter.commitReplay(consumerReplayPlans, replacementStockEntryId, quantityBreakdown)

        val stockRevision = stockRevisionRepository.save(
            StockRevisionEntity(
                sourceType = stockLayerRevisionRequest.sourceType,
                sourceReferenceNumber = stockLayerRevisionRequest.sourceReferenceNumber,
                revisedStockEntryId = stockEntryBeingRevisedId,
                replacementStockEntryId = replacementStockEntryId,
                reason = stockLayerRevisionRequest.reason,
            ).also { it.referenceNumber = stockRevisionReferenceNumber }
        )
        return StockRevisionOutcome(stockRevision, ConsumerCostChange.ofPlans(consumerReplayPlans))
    }
}
