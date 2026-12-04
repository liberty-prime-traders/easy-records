package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale.api.ConfirmedSalePersister
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveRequest
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveResult
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.PersistedSalePayment
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.SessionToSaveRequestMapper
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.enums.SystemContact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.commit.SaleSessionConfirmer
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

@WithDefaultLocationSession
class SaleSessionConfirmerTest {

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
    private val confirmedSalePersister = mock(ConfirmedSalePersister::class.java) {
        saleSaveResult(SaleStatus.CONFIRMED)
    }
    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java) { invocation ->
        intentServiceCalls += IntentServiceCall(invocation.method.name, invocation.arguments.toList())
        null
    }

    private val saleSessionConfirmer = SaleSessionConfirmer(
        saleSessionStore = saleSessionStore,
        saleSessionAssembler = mock(SaleSessionAssembler::class.java),
        saleSessionValidator = mock(SaleSessionValidator::class.java) { invocation ->
            if (invocation.method.name == "validatedForSave") invocation.getArgument<SaleSession>(0) else null
        },
        sessionToSaveRequestMapper = sessionToSaveRequestMapper,
        confirmedSalePersister = confirmedSalePersister,
        saleActivityRecorder = mock(SaleActivityRecorder::class.java),
        salePaymentIntentService = salePaymentIntentService,
    )

    @Test
    fun `confirming a walk-in sale posts its payments and confirms their intents in the same call`() {
        val stagedPayment = stagedPayment()
        postedPaymentKeys = setOf(stagedPayment.identity.key())
        `when`(saleSessionStore.load(sessionId)).thenReturn(session(SystemContact.WALK_IN.id, listOf(stagedPayment)))

        saleSessionConfirmer.confirm(sessionId)

        assertEquals(listOf(stagedPayment), sessionsPassedToMapper.single().salePayments)
        assertEquals(
            listOf(IntentServiceCall("confirmPosted", listOf(saleId, postedPaymentIdsByKey(stagedPayment)))),
            intentServiceCalls,
        )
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
