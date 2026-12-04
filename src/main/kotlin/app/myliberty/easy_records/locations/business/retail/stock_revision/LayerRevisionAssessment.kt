package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import java.util.UUID

data class LayerRevisionAssessment(
    val quantityBreakdown: QuantityBreakdown,
    val replayResult: ReplayResult,
    val reservationShortfall: ReservationShortfall?,
    val replacementStockEntryId: UUID?,
    val replacementStorageQuantity: ExactQuantity,
) {
    val reservationProblems: List<BlockingProblem> = reservationShortfall?.blockingProblems ?: emptyList()
    val blockingProblems: List<BlockingProblem> = replayResult.problems + reservationProblems
}
