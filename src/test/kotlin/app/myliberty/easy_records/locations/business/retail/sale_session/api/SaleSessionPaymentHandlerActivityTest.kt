package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentAdder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentRemover
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.PositiveMoney
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionPaymentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

@WithDefaultLocationSession
class SaleSessionPaymentHandlerActivityTest {

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 7L
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val voidContexts = mutableListOf<SaleActivityContext?>()
    private val salePaymentService = mock(SalePaymentService::class.java) { invocation ->
        when (invocation.method.name) {
            "voidPayment" -> {
                voidContexts += invocation.getArgument<SaleActivityContext?>(1)
                SalePaymentResponseDto(
                    id = UUID.randomUUID(),
                    referenceNumber = "PAY1",
                    saleId = UUID.randomUUID(),
                    amount = BigDecimal("10.00"),
                    reference = null,
                    paymentDate = null,
                    paymentMethodName = "Cash",
                    voidedReason = "Returned",
                )
            }
            else -> null
        }
    }
    private val paymentMethodId = UUID.randomUUID()
    private val paymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java).also {
        `when`(it.getNamesById()).thenReturn(mapOf(paymentMethodId to "Cash"))
        `when`(it.isAcceptedAtPointOfSale(anyNonNull(UUID::class.java))).thenReturn(true)
    }
    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java)
    private val savedSaleId = UUID.randomUUID()
    private val stagedPaymentPoster = mock(StagedPaymentPoster::class.java) { invocation ->
        if (invocation.method.name == "postStagedPayments") {
            invocation.getArgument<SaleSession>(0).copy(saleId = savedSaleId, saleVersion = 1L)
        } else null
    }
    private val sessionPaymentActivityRecorder = SessionPaymentActivityRecorder(
        saleActivityRecorder,
        paymentMethodDataFetcher,
    )
    private val saleSessionPaymentHandler = SaleSessionPaymentHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        saleSessionDraftRecovery = mock(SaleSessionDraftRecovery::class.java) { it.getArgument<SaleSession>(0) },
        sessionPaymentAdder = SessionPaymentAdder(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            saleActivityRecorder = saleActivityRecorder,
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            stagedPaymentPoster = stagedPaymentPoster,
            saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
            paymentMethodDataFetcher = paymentMethodDataFetcher,
        ),
        sessionPaymentRemover = SessionPaymentRemover(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        ),
    )

    @Test
    fun `adding a payment to an unsaved sale saves the draft and writes one payment row with the method and amount`() {
        val amount = PositiveMoney.of(BigDecimal("10.00"))
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession())

        saleSessionPaymentHandler.add(
            sessionId,
            SaleSessionPaymentAddDto(paymentMethodId = paymentMethodId, amount = amount),
        )

        verify(saleActivityRecorder).recordSucceeded(
            SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = setOf(savedSaleId)),
            SaleActivityAction.PAYMENT_ADDED,
            mapOf(
                SaleActivityDetail.PAYMENT_METHOD to "Cash",
                SaleActivityDetail.AMOUNT to "KES 10.00",
            ),
        )
    }

    @Test
    fun `removing a payment that is not yet recorded writes one payment row with its method and amount`() {
        val payment = SaleSessionPayment(
            identity = SessionIdentity.mintFreshIdentity(),
            paymentMethodId = paymentMethodId,
            amount = BigDecimal("10.00"),
            reference = null,
            paymentDate = null,
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(listOf(payment)))

        saleSessionPaymentHandler.remove(sessionId, SaleSessionPaymentRemoveDto(identity = payment.identity))

        verify(saleActivityRecorder).recordSucceeded(
            activityContext(),
            SaleActivityAction.PAYMENT_REMOVED,
            mapOf(SaleActivityDetail.PAYMENT_METHOD to "Cash", SaleActivityDetail.AMOUNT to "KES 10.00"),
        )
    }

    @Test
    fun `removing a saved payment voids it with the session context and leaves the void as its only row`() {
        val payment = SaleSessionPayment(
            identity = SessionIdentity.persisted(UUID.randomUUID()),
            paymentMethodId = paymentMethodId,
            amount = BigDecimal("10.00"),
            reference = null,
            paymentDate = null,
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(listOf(payment)))

        saleSessionPaymentHandler.remove(
            sessionId,
            SaleSessionPaymentRemoveDto(identity = payment.identity, voidReason = "Returned"),
        )

        assertEquals(listOf<SaleActivityContext?>(activityContext()), voidContexts)
        verifyNoInteractions(saleActivityRecorder)
    }

    @Test
    fun `a refused void of a saved payment is labelled as a void, not a removal`() {
        val payment = SaleSessionPayment(
            identity = SessionIdentity.persisted(UUID.randomUUID()),
            paymentMethodId = paymentMethodId,
            amount = BigDecimal("10.00"),
            reference = null,
            paymentDate = null,
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(savedSession(listOf(payment)))

        val saleFailure = assertThrows<SaleFailure> {
            saleSessionPaymentHandler.remove(sessionId, SaleSessionPaymentRemoveDto(identity = payment.identity))
        }

        assertEquals(SaleFailureCode.Payment.VOID_REASON_REQUIRED, saleFailure.code)
        assertEquals(SaleActivityAction.PAYMENT_VOIDED, saleFailure.action)
    }

    private fun savedSession(salePayments: List<SaleSessionPayment> = emptyList()): SaleSession =
        SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .withSalePayments(salePayments)
            .build()
            .copy(sessionRef = sessionRef)

    private fun activityContext() = SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet())
}
