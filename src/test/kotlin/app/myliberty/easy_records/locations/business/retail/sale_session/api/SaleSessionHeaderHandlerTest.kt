package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import org.mockito.Mockito.doThrow
import app.myliberty.easy_records.util.enums.SystemContact
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionHeaderHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.PendingConsolidation
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

class SaleSessionHeaderHandlerTest {

    private val sessionId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java)
    private val saleUpdater = mock(SaleUpdater::class.java)
    private val contactService = mock(ContactService::class.java)
    private val saleSessionHeaderHandler = SaleSessionHeaderHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = SaleSessionValidator(
            mock(AdjustmentReasonService::class.java), mock(LocationProductService::class.java)
        ),
        contactService = contactService,
        saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
        saleUpdater = saleUpdater,
        stagedPaymentPoster = mock(StagedPaymentPoster::class.java) { it.getArgument<SaleSession>(0) },
        saleActivityRecorder = mock(SaleActivityRecorder::class.java),
    )

    private val savedSaleId = UUID.randomUUID()
    private val savedSaleVersion = 3L

    private fun session(
        kind: SaleSessionKind,
        originalStatus: SaleStatus = SaleStatus.DRAFT,
        saleId: UUID? = null,
        salePayments: List<SaleSessionPayment> = emptyList(),
    ): SaleSession {
        val saleSession = SaleSession(
            sessionId = sessionId,
            locationId = UUID.randomUUID(),
            saleId = saleId,
            saleVersion = savedSaleVersion.takeIf { saleId != null },
            productsVersion = 0L,
            productsReservedAtVersion = 0L,
            originalStatus = originalStatus,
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
            salePayments = salePayments,
            totals = SaleSessionTotals.ZERO,
            kind = kind,
            pendingConsolidation = if (kind == SaleSessionKind.PENDING_CONSOLIDATION) {
                PendingConsolidation(emptyList(), emptyMap())
            } else {
                null
            },
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)
        return saleSession
    }

    @Test
    fun `a pending consolidation keeps its contact, sold by and date sold`() {
        session(SaleSessionKind.PENDING_CONSOLIDATION)

        listOf(
            SaleSessionHeaderUpdateDto(contactId = Optional.of(UUID.randomUUID())),
            SaleSessionHeaderUpdateDto(soldById = Optional.of(UUID.randomUUID())),
            SaleSessionHeaderUpdateDto(dateSold = Optional.of(OffsetDateTime.now())),
        ).forEach { headerUpdateDto ->
            assertThrows(LibertyGenericException::class.java) {
                saleSessionHeaderHandler.update(sessionId, headerUpdateDto)
            }
        }
        verifyNoInteractions(saleSessionUpdateFinalizer)
    }

    @Test
    fun `a pending consolidation accepts a notes change`() {
        session(SaleSessionKind.PENDING_CONSOLIDATION)

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(notes = Optional.of("S1 - gate")))
    }

    @Test
    fun `a sale still accepts a contact change`() {
        session(SaleSessionKind.SALE)

        saleSessionHeaderHandler.update(
            sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(UUID.randomUUID()))
        )
    }

    @Test
    fun `a contact can be replaced but never cleared, and a refused clear finalizes nothing`() {
        session(SaleSessionKind.SALE)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.empty()))
        }

        assertEquals("Customer is required.", refusal.message)
        verifyNoInteractions(saleSessionUpdateFinalizer)
    }

    @Test
    fun `a sale with a posted payment refuses a contact change and finalizes nothing`() {
        session(SaleSessionKind.SALE, saleId = savedSaleId, salePayments = listOf(postedPayment()))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionHeaderHandler.update(
                sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(UUID.randomUUID()))
            )
        }

        assertEquals(
            "The customer cannot change once the sale has a payment; copy the sale instead",
            refusal.message,
        )
        verifyNoInteractions(saleSessionUpdateFinalizer)
    }

    @Test
    fun `clearing the contact of a paid sale is refused as a clear, before the payment lock is reached`() {
        session(SaleSessionKind.SALE, saleId = savedSaleId, salePayments = listOf(postedPayment()))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.empty()))
        }

        assertEquals("Customer is required.", refusal.message)
        verifyNoInteractions(saleSessionUpdateFinalizer)
    }

    @Test
    fun `a paid sale still accepts a notes change`() {
        session(SaleSessionKind.SALE, saleId = savedSaleId, salePayments = listOf(postedPayment()))

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(notes = Optional.of("paid at the till")))

        verify(saleUpdater).updateNotesAtVersion(savedSaleId, "paid at the till", savedSaleVersion)
    }

    private fun postedPayment() = SaleSessionPayment(
        identity = SessionIdentity.persisted(UUID.randomUUID()),
        paymentMethodId = UUID.randomUUID(),
        amount = BigDecimal("10.00"),
        reference = null,
        paymentDate = null,
    )

    @Test
    fun `a contact change requires an active customer`() {
        session(SaleSessionKind.SALE)
        val newContactId = UUID.randomUUID()

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(newContactId)))

        verify(contactService).requireActiveCustomer(newContactId)
    }

    @Test
    fun `a contact change to a contact that is not a customer is rejected before the session is finalized`() {
        session(SaleSessionKind.SALE)
        val supplierOnlyContactId = UUID.randomUUID()
        doThrow(LibertyGenericException("Contact Ada is not a customer"))
            .`when`(contactService).requireActiveCustomer(supplierOnlyContactId)

        assertThrows(LibertyGenericException::class.java) {
            saleSessionHeaderHandler.update(
                sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(supplierOnlyContactId))
            )
        }

        verifyNoInteractions(saleSessionUpdateFinalizer)
    }

    @Test
    fun `a contact change to the walk-in customer needs no contact lookup`() {
        session(SaleSessionKind.SALE)

        saleSessionHeaderHandler.update(
            sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(SystemContact.WALK_IN.id))
        )

        verifyNoInteractions(contactService)
    }

    @Test
    fun `notes on a cart with no sale yet stay in the session until it is saved`() {
        session(SaleSessionKind.SALE, SaleStatus.DRAFT, saleId = null)

        saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(notes = Optional.of("gate")))

        verifyNoInteractions(saleUpdater)
    }

    @Test
    fun `notes on a sale that exists are written to it at once, whatever its status`() {
        listOf(SaleStatus.DRAFT, SaleStatus.CONFIRMED, SaleStatus.VOIDED, SaleStatus.DISCARDED).forEach { status ->
            session(SaleSessionKind.SALE, status, savedSaleId)

            saleSessionHeaderHandler.update(sessionId, SaleSessionHeaderUpdateDto(notes = Optional.of("gate")))

            verify(saleUpdater).updateNotesAtVersion(savedSaleId, "gate", savedSaleVersion)
            clearInvocations(saleUpdater)
        }
    }

    @Test
    fun `a read-only sale still refuses a contact change`() {
        session(SaleSessionKind.SALE, SaleStatus.CONFIRMED, savedSaleId)

        assertThrows(LibertyGenericException::class.java) {
            saleSessionHeaderHandler.update(
                sessionId, SaleSessionHeaderUpdateDto(contactId = Optional.of(UUID.randomUUID()))
            )
        }
        verifyNoInteractions(saleUpdater)
    }
}
