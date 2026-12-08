package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentVoidCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentCancelReason
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class SessionPaymentRemover(
    private val salePaymentService: SalePaymentService,
    private val salePaymentIntentService: SalePaymentIntentService,
    private val sessionPaymentActivityRecorder: SessionPaymentActivityRecorder,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
) {

    fun remove(saleSession: SaleSession, paymentRemoveDto: SaleSessionPaymentRemoveDto): SaleSessionResponseDto {
        val targetPaymentKey = paymentRemoveDto.identity.key()
        val targetSaleSessionPayment = saleSession.salePayments.firstOrNull { it.identity.key() == targetPaymentKey }
            ?: throw SaleFailure(SaleFailureCode.Payment.NOT_ON_SESSION, "Payment not found on session")
        val persistedPaymentId = targetSaleSessionPayment.identity.id
        val refreshedSession = if (persistedPaymentId == null) {
            saleSession.saleId?.let { saleId ->
                salePaymentIntentService.cancelIfRecorded(
                    saleId, targetPaymentKey, SalePaymentIntentCancelReason.REMOVED_IN_SESSION
                )
            }
            sessionPaymentActivityRecorder.record(saleSession, SaleActivityAction.PAYMENT_REMOVED, targetSaleSessionPayment)
            saleSession.copy(
                salePayments = saleSession.salePayments.filter { it.identity.key() != targetPaymentKey }
            )
        } else {
            try {
                voidSavedPayment(saleSession, targetPaymentKey, persistedPaymentId, paymentRemoveDto.voidReason)
            } catch (saleFailure: SaleFailure) {
                throw saleFailure.withActionIfUnset(SaleActivityAction.PAYMENT_VOIDED)
            }
        }
        return saleSessionUpdateFinalizer.finalize(refreshedSession)
    }

    private fun voidSavedPayment(
        saleSession: SaleSession,
        targetPaymentKey: UUID,
        persistedPaymentId: UUID,
        voidReason: String?,
    ): SaleSession {
        val requiredVoidReason = voidReason ?: throw SaleFailure(
            SaleFailureCode.Payment.VOID_REASON_REQUIRED,
            "voidReason is required when voiding a recorded payment"
        )
        val voidPaymentResponse = salePaymentService.voidPayment(
            SalePaymentVoidCreateDto(salePaymentId = persistedPaymentId, reason = requiredVoidReason),
            saleSession.activityContextOrNull(),
        )
        return saleSession.copy(
            saleVersion = voidPaymentResponse.updatedSaleVersion ?: saleSession.saleVersion,
            salePayments = saleSession.salePayments.map { saleSessionPayment ->
                if (saleSessionPayment.identity.key() == targetPaymentKey) {
                    saleSessionPayment.copy(voidedReason = voidPaymentResponse.voidedReason)
                } else saleSessionPayment
            },
        )
    }
}
