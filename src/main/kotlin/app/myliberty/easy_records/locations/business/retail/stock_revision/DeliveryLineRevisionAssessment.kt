package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.delivery.api.ValidatedDeliveryLineRevisionDto
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import java.util.UUID

data class DeliveryLineRevisionAssessment(
    val validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto,
    val layerRevisionAssessment: LayerRevisionAssessment,
) {
    val quantityBreakdown: QuantityBreakdown get() = layerRevisionAssessment.quantityBreakdown
    val replayResult: ReplayResult get() = layerRevisionAssessment.replayResult
    val replacementStockEntryId: UUID? get() = layerRevisionAssessment.replacementStockEntryId
    val reservationProblems: List<BlockingProblem> get() = layerRevisionAssessment.reservationProblems
    val blockingProblems: List<BlockingProblem> =
        validatedDeliveryLineRevision.problems + layerRevisionAssessment.blockingProblems

    companion object {
        fun of(
            validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto,
            quantityBreakdown: QuantityBreakdown,
            replayResult: ReplayResult,
            reservationShortfall: ReservationShortfall?,
            replacementStockEntryId: UUID? = null,
        ) = DeliveryLineRevisionAssessment(
            validatedDeliveryLineRevision,
            LayerRevisionAssessment(
                quantityBreakdown = quantityBreakdown,
                replayResult = replayResult,
                reservationShortfall = reservationShortfall,
                replacementStockEntryId = replacementStockEntryId,
                replacementStorageQuantity = validatedDeliveryLineRevision.replacementStorageQuantity,
            )
        )
    }
}
