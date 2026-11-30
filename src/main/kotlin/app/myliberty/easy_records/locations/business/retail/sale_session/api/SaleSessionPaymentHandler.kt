package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentVoidCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.util.business.DisplayFormatters
import org.springframework.stereotype.Service
import java.time.OffsetDateTime
import java.util.UUID

@Service
class SaleSessionPaymentHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val salePaymentService: SalePaymentService,
    private val saleActivityRecorder: SaleActivityRecorder,
    private val paymentMethodDataFetcher: PaymentMethodDataFetcher,
) {

    @TransactionalOnLocationSchema
    fun add(sessionId: UUID, paymentAddDto: SaleSessionPaymentAddDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.canAddPayments(saleSession)
        val persistedPaymentOutcome = if (saleSession.originalStatus == SaleStatus.CONFIRMED) {
            val saleId = saleSession.saleId ?: throw SaleFailure(
                SaleFailureCode.Session.MISSING_SALE_ID,
                "CONFIRMED session is missing a saleId"
            )
            persistPayment(saleId, paymentAddDto)
        } else {
            PersistedPaymentOutcome(SessionIdentity.mintFreshIdentity(), null)
        }
        val newSaleSessionPayment = SaleSessionPayment(
            identity = persistedPaymentOutcome.identity,
            paymentMethodId = paymentAddDto.paymentMethodId,
            amount = paymentAddDto.amount.toBigDecimal(),
            reference = paymentAddDto.reference,
            paymentDate = persistedPaymentOutcome.paymentDate ?: paymentAddDto.paymentDate,
        )
        val updatedSession = saleSession.copy(
            saleVersion = persistedPaymentOutcome.updatedSaleVersion ?: saleSession.saleVersion,
            salePayments = saleSession.salePayments + newSaleSessionPayment,
        )
        recordPaymentActivity(saleSession, SaleActivityAction.PAYMENT_ADDED, newSaleSessionPayment)
        return saleSessionUpdateFinalizer.finalize(updatedSession)
    }

    private fun persistPayment(saleId: UUID, paymentAddDto: SaleSessionPaymentAddDto): PersistedPaymentOutcome {
        val recordPaymentResponse = salePaymentService.recordPayment(
            SalePaymentCreateDto(
                saleId = saleId,
                paymentMethodId = paymentAddDto.paymentMethodId,
                amount = paymentAddDto.amount,
                reference = paymentAddDto.reference,
                paymentDate = paymentAddDto.paymentDate,
            )
        )
        return PersistedPaymentOutcome(
            identity = SessionIdentity.persisted(recordPaymentResponse.id),
            updatedSaleVersion = recordPaymentResponse.updatedSaleVersion,
            paymentDate = recordPaymentResponse.paymentDate,
        )
    }

    private data class PersistedPaymentOutcome(
        val identity: SessionIdentity,
        val updatedSaleVersion: Long?,
        val paymentDate: OffsetDateTime? = null,
    )

    @TransactionalOnLocationSchema
    fun remove(sessionId: UUID, paymentRemoveDto: SaleSessionPaymentRemoveDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.REMOVE_PAYMENT)
        val targetPaymentKey = paymentRemoveDto.identity.key()
        val targetSaleSessionPayment = saleSession.salePayments.firstOrNull { it.identity.key() == targetPaymentKey }
            ?: throw SaleFailure(SaleFailureCode.Payment.NOT_ON_SESSION, "Payment not found on session")
        val persistedPaymentId = targetSaleSessionPayment.identity.id
        val refreshedSession = if (persistedPaymentId == null) {
            recordPaymentActivity(saleSession, SaleActivityAction.PAYMENT_REMOVED, targetSaleSessionPayment)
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

    private fun recordPaymentActivity(
        saleSession: SaleSession,
        saleActivityAction: SaleActivityAction,
        saleSessionPayment: SaleSessionPayment,
    ) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        saleActivityRecorder.recordSucceeded(
            saleActivityContext,
            saleActivityAction,
            mapOf(
                SaleActivityDetail.PAYMENT_METHOD to paymentMethodDataFetcher.getNamesById()[saleSessionPayment.paymentMethodId],
                SaleActivityDetail.AMOUNT to DisplayFormatters.formatCurrency(saleSessionPayment.amount),
            ),
        )
    }

}
