package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationPromoter
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionCopier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionInMemoryStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLoader
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.ConsolidationActivityRecorder
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import org.mockito.Mockito.mock
import java.time.OffsetDateTime
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.PendingConsolidation
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals

class SaleSessionHandlerUnsavedListTest {

    private var sessionsHandedToAssembler: List<SaleSession> = emptyList()
    private val saleSessionStore = SaleSessionInMemoryStore()
    private val saleSessionAssembler = mock(SaleSessionAssembler::class.java) { invocation ->
        sessionsHandedToAssembler = invocation.getArgument(0)
        emptyList<SaleSessionSummaryDto>()
    }
    private val saleSessionHandler = SaleSessionHandler(
        saleSessionStore = saleSessionStore,
        saleSessionLoader = mock(SaleSessionLoader::class.java),
        saleSessionCopier = mock(SaleSessionCopier::class.java),
        saleSessionAssembler = saleSessionAssembler,
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        pendingConsolidationPromoter = mock(PendingConsolidationPromoter::class.java),
        saleActivityRecorder = mock(SaleActivityRecorder::class.java),
        consolidationActivityRecorder = mock(ConsolidationActivityRecorder::class.java),
        contactService = mock(ContactService::class.java),
    )

    private fun session(saleId: UUID?, kind: SaleSessionKind): SaleSession = SaleSession(
        sessionId = UUID.randomUUID(),
        locationId = UUID.randomUUID(),
        saleId = saleId,
        saleVersion = null,
        productsVersion = 0L,
        productsReservedAtVersion = 0L,
        originalStatus = SaleStatus.DRAFT,
        createdById = UUID.randomUUID(),
        createdAt = OffsetDateTime.now(),
        lastUpdatedAt = OffsetDateTime.now(),
        lastAccessedById = UUID.randomUUID(),
        lastAccessedAt = OffsetDateTime.now(),
        header = SaleSessionHeader(
            referenceNumber = null, contactId = UUID.randomUUID(), soldById = null, dateSold = null, notes = null
        ),
        saleLines = emptyList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        totals = SaleSessionTotals.ZERO,
        kind = kind,
        pendingConsolidation = if (kind == SaleSessionKind.PENDING_CONSOLIDATION) {
            PendingConsolidation(emptyList(), emptyMap())
        } else {
            null
        },
    )

    @Test
    fun `the unsaved list holds new sales and pending consolidations, not sessions of saved sales`() {
        val newSaleSession = session(null, SaleSessionKind.SALE)
        val pendingSession = session(null, SaleSessionKind.PENDING_CONSOLIDATION)
        val savedSaleSession = session(UUID.randomUUID(), SaleSessionKind.SALE)
        listOf(newSaleSession, pendingSession, savedSaleSession).forEach(saleSessionStore::save)

        saleSessionHandler.getSessionsForUnsavedSales(mineOnly = false)

        assertEquals(
            setOf(newSaleSession.sessionId, pendingSession.sessionId),
            sessionsHandedToAssembler.map { it.sessionId }.toSet()
        )
    }
}
