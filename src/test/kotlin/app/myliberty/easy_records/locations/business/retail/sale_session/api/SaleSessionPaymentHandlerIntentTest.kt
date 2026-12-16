package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentAdder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentRemover
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.NewSalePaymentIntent
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentCancelReason
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.enums.SystemContact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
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
class SaleSessionPaymentHandlerIntentTest {

    private data class IntentServiceCall(val methodName: String, val arguments: List<Any?>)

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 9L
    private val savedSaleId = UUID.randomUUID()
    private val paymentMethodId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val intentServiceCalls = mutableListOf<IntentServiceCall>()
    private val sessionsPassedToPersister = mutableListOf<SaleSession>()
    private var sessionRecoveredFromSavedDraft: SaleSession? = null

    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java) { invocation ->
        intentServiceCalls += IntentServiceCall(invocation.method.name, invocation.arguments.toList())
        if (invocation.method.returnType == Boolean::class.javaPrimitiveType) false else null
    }

    private val stagedPaymentPoster = mock(StagedPaymentPoster::class.java) { invocation ->
        if (invocation.method.name == "postStagedPayments") {
            val sessionBeingPosted = invocation.getArgument<SaleSession>(0)
            sessionsPassedToPersister += sessionBeingPosted
            val savedSession = sessionBeingPosted.copy(saleId = sessionBeingPosted.saleId ?: savedSaleId, saleVersion = 1L)
            invocation.getArgument<(UUID) -> Unit>(1)(savedSession.requiredSaleId())
            savedSession
        } else null
    }

    private val salePaymentService = mock(SalePaymentService::class.java) { invocation ->
        if (invocation.method.name == "recordPayment") {
            SalePaymentResponseDto(
                id = UUID.randomUUID(),
                referenceNumber = "PAY1",
                saleId = savedSaleId,
                amount = BigDecimal("10.00"),
                reference = null,
                paymentDate = null,
                paymentMethodName = "Cash",
            )
        } else null
    }

    private val sessionPaymentActivityRecorder = SessionPaymentActivityRecorder(
        mock(SaleActivityRecorder::class.java),
        mock(PaymentMethodDataFetcher::class.java).also {
                    `when`(it.getNamesById()).thenReturn(mapOf(paymentMethodId to "Cash"))
                },
    )
    private val saleSessionPaymentHandler = SaleSessionPaymentHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        saleSessionDraftRecovery = mock(SaleSessionDraftRecovery::class.java) {
            sessionRecoveredFromSavedDraft ?: it.getArgument<SaleSession>(0)
        },
        sessionPaymentAdder = SessionPaymentAdder(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            saleActivityRecorder = mock(SaleActivityRecorder::class.java),
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            stagedPaymentPoster = stagedPaymentPoster,
            saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
            paymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java).also {
                `when`(it.isAcceptedAtPointOfSale(anyNonNull(UUID::class.java))).thenReturn(true)
            },
        ),
        sessionPaymentRemover = SessionPaymentRemover(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        ),
    )

    private val tenShillings = SaleSessionPaymentAddDto(
        paymentMethodId = paymentMethodId,
        amount = PositiveMoney.of(BigDecimal("10.00")),
    )

    @Test
    fun `a payment is handed to the persister with its intent recorded against the sale it returns`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(unsavedSession(SystemContact.WALK_IN.id))

        saleSessionPaymentHandler.add(sessionId, tenShillings)

        val mintedPaymentKey = sessionsPassedToPersister.single().salePayments.single().identity.key()
        assertEquals(
            listOf(
                IntentServiceCall(
                    "record",
                    listOf(
                        NewSalePaymentIntent(
                            saleId = savedSaleId,
                            sessionRef = sessionRef,
                            sessionPaymentKey = mintedPaymentKey,
                            paymentMethodId = paymentMethodId,
                            amount = BigDecimal("10.00"),
                            reference = null,
                            paymentDate = null,
                        )
                    ),
                ),
            ),
            intentServiceCalls,
        )
    }

    @Test
    fun `a payment on a draft that already has a sale records its intent against that sale`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(draftSession())

        saleSessionPaymentHandler.add(sessionId, tenShillings)

        assertEquals(listOf("record"), intentServiceCalls.map { it.methodName })
        assertEquals(savedSaleId, (intentServiceCalls.single().arguments.single() as NewSalePaymentIntent).saleId)
    }

    @Test
    fun `retrying a first payment after the store lost the draft records the intent on the saved sale`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(unsavedSession(SystemContact.WALK_IN.id))
        sessionRecoveredFromSavedDraft = draftSession()

        saleSessionPaymentHandler.add(sessionId, tenShillings)

        assertEquals(savedSaleId, sessionsPassedToPersister.single().saleId)
        assertEquals(savedSaleId, (intentServiceCalls.single().arguments.single() as NewSalePaymentIntent).saleId)
    }

    @Test
    fun `a payment on a confirmed sale is recorded at once and writes no intent`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(draftSession(SaleStatus.CONFIRMED))

        saleSessionPaymentHandler.add(sessionId, tenShillings)

        assertTrue(intentServiceCalls.isEmpty())
        assertTrue(sessionsPassedToPersister.isEmpty())
    }

    @Test
    fun `removing a payment that is still in the session cancels its intent`() {
        val stagedPayment = stagedPayment()
        `when`(saleSessionStore.load(sessionId)).thenReturn(draftSession(salePayments = listOf(stagedPayment)))

        saleSessionPaymentHandler.remove(sessionId, SaleSessionPaymentRemoveDto(identity = stagedPayment.identity))

        assertEquals(
            listOf(
                IntentServiceCall(
                    "cancelIfRecorded",
                    listOf(savedSaleId, stagedPayment.identity.key(), SalePaymentIntentCancelReason.REMOVED_IN_SESSION),
                )
            ),
            intentServiceCalls,
        )
    }

    private fun stagedPayment() = SaleSessionPayment(
        identity = SessionIdentity.mintFreshIdentity(),
        paymentMethodId = paymentMethodId,
        amount = BigDecimal("10.00"),
        reference = null,
        paymentDate = null,
    )

    private fun unsavedSession(contactId: UUID): SaleSession =
        SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, contactId, null, null, null))
            .build()
            .copy(sessionRef = sessionRef)

    private fun draftSession(
        status: SaleStatus = SaleStatus.DRAFT,
        salePayments: List<SaleSessionPayment> = emptyList(),
    ): SaleSession =
        SaleSessionBuilder(sessionId)
            .linkedToPersistedSale(savedSaleId, 1L, status)
            .withHeader(SaleSessionHeader(null, SystemContact.WALK_IN.id, null, null, null))
            .withSalePayments(salePayments)
            .build()
            .copy(sessionRef = sessionRef)
}
