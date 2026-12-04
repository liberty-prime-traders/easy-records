package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerPreviewer
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.springframework.stereotype.Component
import java.util.UUID

// The placeholder reference of the unsaved replacement layer and of the stock revision that has not been drawn yet.
const val PREVIEW_REFERENCE = "PREVIEW"

data class LayerRevisionAssessmentRequest(
    val stockEntryBeingRevisedId: UUID,
    val locationProductId: UUID,
    val quantityBreakdown: QuantityBreakdown,
    val replacementStorageQuantity: ExactQuantity,
    val storageQuantityChange: ExactQuantity,
    val previewReplacementLayerRequestFactory: StockReplacementLayerRequestFactory,
    val sourceWording: RevisionSourceWording = RevisionSourceWording.DELIVERY,
)

@Component
@TransactionalOnLocationSchema(readOnly = true)
class ReplayOnRevisedLayerAssessor(
    private val netConsumptionCalculator: NetConsumptionCalculator,
    private val stockReplacementLayerPreviewer: StockReplacementLayerPreviewer,
    private val replayPlanner: ReplayPlanner,
    private val reservationShortfallChecker: ReservationShortfallChecker,
) {

    fun assess(layerRevisionAssessmentRequest: LayerRevisionAssessmentRequest): LayerRevisionAssessment {
        val quantityBreakdown = layerRevisionAssessmentRequest.quantityBreakdown
        val consumptionsOnRevisedLayer = netConsumptionCalculator.calculateNetConsumptions(
            layerRevisionAssessmentRequest.stockEntryBeingRevisedId
        )
        val problemsOfUnrestatableConsumers = RestatableConsumers.problemsOf(
            consumptionsOnRevisedLayer, layerRevisionAssessmentRequest.sourceWording
        )
        if (problemsOfUnrestatableConsumers.isNotEmpty()) {
            return LayerRevisionAssessment(
                quantityBreakdown,
                ReplayResult(emptyList(), problemsOfUnrestatableConsumers),
                null,
                null,
                layerRevisionAssessmentRequest.replacementStorageQuantity
            )
        }
        val replacementLayerPreview = stockReplacementLayerPreviewer.previewReplacement(
            layerRevisionAssessmentRequest.previewReplacementLayerRequestFactory.create(PREVIEW_REFERENCE)
        )
        val replayResult = replayPlanner.planReplayForPreview(
            consumptionsOnRevisedLayer,
            replacementLayerPreview.fifoEntries,
            PREVIEW_REFERENCE,
            quantityBreakdown,
            layerRevisionAssessmentRequest.sourceWording
        )
        val reservationShortfall = if (replayResult.problems.isEmpty()) {
            reservationShortfallChecker.shortfallAfterPendingChange(
                layerRevisionAssessmentRequest.locationProductId,
                layerRevisionAssessmentRequest.storageQuantityChange,
                quantityBreakdown
            )
        } else {
            null
        }
        return LayerRevisionAssessment(
            quantityBreakdown,
            replayResult,
            reservationShortfall,
            replacementLayerPreview.replacementStockEntryId,
            layerRevisionAssessmentRequest.replacementStorageQuantity
        )
    }
}
