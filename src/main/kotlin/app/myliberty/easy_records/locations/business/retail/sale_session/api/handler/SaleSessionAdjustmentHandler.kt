package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import java.util.UUID

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.PriceAdjustmentMethod
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import org.springframework.stereotype.Service
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionAdjustmentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionAdjustmentHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    @TransactionalOnLocationSchema
    fun add(sessionId: UUID, adjustmentAddDto: SaleSessionAdjustmentAddDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, addAction(adjustmentAddDto))
        saleSessionValidator.guardReasonIsNotPriceOverride(adjustmentAddDto.adjustmentReasonId)
        if (adjustmentAddDto.relatedSaleLineIdentity != null) {
            val targetLineKey = adjustmentAddDto.relatedSaleLineIdentity.key()
            if (saleSession.saleLines.none { it.identity.key() == targetLineKey }) {
                throw SaleFailure(
                    SaleFailureCode.Adjustment.LINE_NOT_ON_SALE,
                    "Adjustment references a line that is not on the sale"
                )
            }
        }
        val newSaleSessionAdjustment = SaleSessionAdjustment(
            identity = SessionIdentity.mintFreshIdentity(),
            relatedSaleLineIdentity = adjustmentAddDto.relatedSaleLineIdentity,
            adjustmentReasonId = adjustmentAddDto.adjustmentReasonId,
            direction = adjustmentAddDto.direction,
            calculationMethod = PriceAdjustmentMethod.PERCENTAGE,
            value = adjustmentAddDto.percentage.toBigDecimal(),
            note = adjustmentAddDto.note,
            approvedById = adjustmentAddDto.approvedById,
        )
        val updatedSaleSession = saleSession.copy(saleAdjustments = saleSession.saleAdjustments + newSaleSessionAdjustment)
        saleSession.activityContextOrNull()?.let { saleActivityContext ->
            saleActivityRecorder.recordSucceeded(
                saleActivityContext,
                SaleActivityAction.ADJUSTMENT_ADDED,
                mapOf(
                    SaleActivityDetail.ADJUSTMENT_REASON_ID to adjustmentAddDto.adjustmentReasonId.toString(),
                    SaleActivityDetail.LINE_SCOPED to (adjustmentAddDto.relatedSaleLineIdentity != null),
                ),
            )
        }
        return saleSessionUpdateFinalizer.finalize(updatedSaleSession)
    }

    private fun addAction(adjustmentAddDto: SaleSessionAdjustmentAddDto): SaleSessionAction =
        if (adjustmentAddDto.relatedSaleLineIdentity != null) {
            SaleSessionAction.ADD_LINE_ADJUSTMENT
        } else {
            SaleSessionAction.ADD_ORDER_LEVEL_ADJUSTMENT
        }

    @TransactionalOnLocationSchema
    fun remove(sessionId: UUID, rowIdentityDto: SaleSessionRowIdentityDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.REMOVE_ADJUSTMENT)
        val targetAdjustmentKey = rowIdentityDto.identity.key()
        val removedSaleAdjustment = saleSession.saleAdjustments.firstOrNull { it.identity.key() == targetAdjustmentKey }
            ?: throw SaleFailure(SaleFailureCode.Adjustment.NOT_ON_SESSION, "Adjustment not found on session")
        val survivingSaleAdjustments = saleSession.saleAdjustments.filter { it.identity.key() != targetAdjustmentKey }
        val updatedSaleSession = saleSession.copy(saleAdjustments = survivingSaleAdjustments)
        saleSession.activityContextOrNull()?.let { saleActivityContext ->
            saleActivityRecorder.recordSucceeded(
                saleActivityContext,
                SaleActivityAction.ADJUSTMENT_REMOVED,
                mapOf(
                    SaleActivityDetail.ADJUSTMENT_REASON_ID to removedSaleAdjustment.adjustmentReasonId.toString(),
                    SaleActivityDetail.LINE_SCOPED to (removedSaleAdjustment.relatedSaleLineIdentity != null),
                ),
            )
        }
        return saleSessionUpdateFinalizer.finalize(updatedSaleSession)
    }

}
