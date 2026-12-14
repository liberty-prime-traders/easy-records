package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale.api.DraftSalePersister
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveRequest
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveResult
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.PersistedSalePayment
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionDraftSaver
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.SessionToSaveRequestMapper
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.enums.SystemContact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class StagedPaymentPosterTest {

    private data class IntentServiceCall(val methodName: String, val arguments: List<Any?>)

    private val sessionId = UUID.randomUUID()
    private val saleId = UUID.randomUUID()
    private val salePaymentId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val sessionsPassedToMapper = mutableListOf<SaleSession>()
    private val intentServiceCalls = mutableListOf<IntentServiceCall>()
    private var postedPaymentKeys: Set<UUID> = emptySet()

    private val sessionToSaveRequestMapper = mock(SessionToSaveRequestMapper::class.java) { invocation ->
        sessionsPassedToMapper += invocation.getArgument<SaleSession>(0)
        mock(SaleSaveRequest::class.java)
    }
    private val draftSalePersister = mock(DraftSalePersister::class.java) { saleSaveResult(SaleStatus.DRAFT) }
    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java) { invocation ->
        intentServiceCalls += IntentServiceCall(invocation.method.name, invocation.arguments.toList())
        null
    }

    private val saleSessionDraftSaver = SaleSessionDraftSaver(
        saleSessionStore = saleSessionStore,
        saleSessionAssembler = mock(SaleSessionAssembler::class.java),
        saleSessionValidator = mock(SaleSessionValidator::class.java) { invocation ->
            if (invocation.method.name == "validatedForSave") invocation.getArgument<SaleSession>(0) else null
        },
        sessionToSaveRequestMapper = sessionToSaveRequestMapper,
        draftSalePersister = draftSalePersister,
        saleActivityRecorder = mock(SaleActivityRecorder::class.java),
        salePaymentIntentService = salePaymentIntentService,
        saleSessionDraftRecovery = mock(SaleSessionDraftRecovery::class.java) { it.getArgument<SaleSession>(0) },
    )
    private val stagedPaymentPoster = StagedPaymentPoster(saleSessionDraftSaver, salePaymentIntentService)

    @Test
    fun `staged payments of a named customer post at once, with the intents recorded before they are confirmed`() {
        val stagedPayment = stagedPayment()
        postedPaymentKeys = setOf(stagedPayment.identity.key())
        val namedSession = session(UUID.randomUUID(), listOf(stagedPayment))

        val postedSession = stagedPaymentPoster.postStagedPayments(namedSession) {
            intentServiceCalls += IntentServiceCall("attachSaleToPaymentIntents", listOf(it))
        }

        assertEquals(listOf(stagedPayment), sessionsPassedToMapper.single().salePayments)
        assertEquals(SessionIdentity.persisted(salePaymentId), postedSession.salePayments.single().identity)
        assertEquals(
            listOf(
                IntentServiceCall("attachSaleToPaymentIntents", listOf(saleId)),
                IntentServiceCall("confirmPosted", listOf(saleId, postedPaymentIdsByKey(stagedPayment))),
            ),
            intentServiceCalls,
        )
    }

    @Test
    fun `staged payments of a walk-in are not posted and no draft is saved for a sale that already exists`() {
        val stagedPayment = stagedPayment()
        val walkInSession = session(SystemContact.WALK_IN.id, listOf(stagedPayment))

        val postedSession = stagedPaymentPoster.postStagedPayments(walkInSession)

        assertTrue(sessionsPassedToMapper.isEmpty())
        assertEquals(listOf(stagedPayment), postedSession.salePayments)
        assertEquals(
            listOf(IntentServiceCall("confirmPosted", listOf(saleId, emptyMap<UUID, UUID>()))),
            intentServiceCalls,
        )
    }

    @Test
    fun `a named session with nothing staged saves no draft`() {
        val namedSession = session(UUID.randomUUID(), emptyList())

        stagedPaymentPoster.postStagedPayments(namedSession)

        assertTrue(sessionsPassedToMapper.isEmpty())
    }

    private fun postedPaymentIdsByKey(stagedPayment: SaleSessionPayment): Map<UUID, UUID> =
        mapOf(stagedPayment.identity.key() to salePaymentId)

    private fun saleSaveResult(saleStatus: SaleStatus) = SaleSaveResult(
        saleId = saleId,
        saleReferenceNumber = "SALE000001",
        newVersion = 1L,
        saleStatus = saleStatus,
        dateSold = null,
        soldById = null,
        saleLineIdsByClientKey = emptyMap(),
        saleAdjustmentIdsByClientKey = emptyMap(),
        persistedSalePaymentsByClientKey = postedPaymentKeys.associateWith {
            PersistedSalePayment(id = salePaymentId, paymentDate = DateTimes.Offset.Now.organization())
        },
    )

    private fun stagedPayment() = SaleSessionPayment(
        identity = SessionIdentity.mintFreshIdentity(),
        paymentMethodId = UUID.randomUUID(),
        amount = BigDecimal("10.00"),
        reference = null,
        paymentDate = null,
    )

    private fun session(contactId: UUID, salePayments: List<SaleSessionPayment>): SaleSession =
        SaleSessionBuilder(sessionId)
            .linkedToPersistedSale(saleId, 1L, SaleStatus.DRAFT)
            .withHeader(SaleSessionHeader(null, contactId, null, null, null))
            .withSalePayments(salePayments)
            .build()
}
