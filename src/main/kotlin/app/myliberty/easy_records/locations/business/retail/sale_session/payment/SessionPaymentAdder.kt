package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.NewSalePaymentIntent
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import org.springframework.stereotype.Component
import java.time.OffsetDateTime
import java.util.UUID

@Component
class SessionPaymentAdder(
    private val salePaymentService: SalePaymentService,
    private val salePaymentIntentService: SalePaymentIntentService,
    private val saleActivityRecorder: SaleActivityRecorder,
    private val sessionPaymentActivityRecorder: SessionPaymentActivityRecorder,
    private val stagedPaymentPoster: StagedPaymentPoster,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val paymentMethodDataFetcher: PaymentMethodDataFetcher,
) {

    fun add(saleSession: SaleSession, paymentAddDto: SaleSessionPaymentAddDto): SaleSessionResponseDto {
        requireAcceptedAtPointOfSale(paymentAddDto.paymentMethodId)
        return if (saleSession.originalStatus == SaleStatus.CONFIRMED) {
            addToConfirmedSale(saleSession, paymentAddDto)
        } else {
            addToDraft(saleSession, paymentAddDto)
        }
    }

    private fun requireAcceptedAtPointOfSale(paymentMethodId: UUID) {
        if (!paymentMethodDataFetcher.isAcceptedAtPointOfSale(paymentMethodId)) {
            val paymentMethodName = paymentMethodDataFetcher.getNamesById().getValue(paymentMethodId)
            throw SaleFailure(
                SaleFailureCode.Payment.PAYMENT_METHOD_NOT_ACCEPTED_AT_POINT_OF_SALE,
                "$paymentMethodName is not accepted at Point of Sale"
            )
        }
    }

    private fun addToConfirmedSale(
        saleSession: SaleSession,
        paymentAddDto: SaleSessionPaymentAddDto,
    ): SaleSessionResponseDto {
        val saleId = saleSession.saleId ?: throw SaleFailure(
            SaleFailureCode.Session.MISSING_SALE_ID,
            "CONFIRMED session is missing a saleId"
        )
        val persistedPaymentOutcome = persistPayment(saleId, paymentAddDto)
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
        sessionPaymentActivityRecorder.record(saleSession, SaleActivityAction.PAYMENT_ADDED, newSaleSessionPayment)
        return saleSessionUpdateFinalizer.finalize(updatedSession)
    }

    private fun addToDraft(saleSession: SaleSession, paymentAddDto: SaleSessionPaymentAddDto): SaleSessionResponseDto {
        val sessionRef = saleSession.sessionRef ?: saleActivityRecorder.allocateSessionRef()
        val newSaleSessionPayment = SaleSessionPayment(
            identity = SessionIdentity.mintFreshIdentity(),
            paymentMethodId = paymentAddDto.paymentMethodId,
            amount = paymentAddDto.amount.toBigDecimal(),
            reference = paymentAddDto.reference,
            paymentDate = paymentAddDto.paymentDate,
        )
        val sessionWithPayment = saleSession.copy(
            sessionRef = sessionRef,
            salePayments = saleSession.salePayments + newSaleSessionPayment,
        )
        val savedSession = stagedPaymentPoster.postStagedPayments(sessionWithPayment) { saleId ->
            salePaymentIntentService.record(
                NewSalePaymentIntent(
                    saleId = saleId,
                    sessionRef = sessionRef,
                    sessionPaymentKey = newSaleSessionPayment.identity.key(),
                    paymentMethodId = newSaleSessionPayment.paymentMethodId,
                    amount = newSaleSessionPayment.amount,
                    reference = newSaleSessionPayment.reference,
                    paymentDate = newSaleSessionPayment.paymentDate,
                )
            )
        }
        sessionPaymentActivityRecorder.record(savedSession, SaleActivityAction.PAYMENT_ADDED, newSaleSessionPayment)
        return saleSessionUpdateFinalizer.finalize(savedSession)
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
}
