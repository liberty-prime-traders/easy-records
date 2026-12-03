package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.QuantityBreakdown

data class OpeningStockRevisionAssessment(
    val validatedOpeningStockRevision: ValidatedOpeningStockRevision?,
    val layerRevisionAssessment: LayerRevisionAssessment?,
    val rejectionProblems: List<BlockingProblem> = emptyList(),
) {
    val quantityBreakdown: QuantityBreakdown? get() = layerRevisionAssessment?.quantityBreakdown
    val blockingProblems: List<BlockingProblem> =
        rejectionProblems + (layerRevisionAssessment?.blockingProblems ?: emptyList())
}
