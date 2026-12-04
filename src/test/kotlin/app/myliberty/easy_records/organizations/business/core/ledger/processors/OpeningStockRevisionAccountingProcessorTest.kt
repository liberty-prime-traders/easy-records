package app.myliberty.easy_records.organizations.business.core.ledger.processors

import app.myliberty.easy_records.messaging.kafka.common.EventSourceContext
import app.myliberty.easy_records.messaging.kafka.transaction.events.OpeningStockRevisedEvent
import app.myliberty.easy_records.organizations.business.core.account.api.EntryType
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerPostingService
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerSourceType
import app.myliberty.easy_records.organizations.business.core.ledger.helpers.LedgerPostingGate
import app.myliberty.easy_records.util.business.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class OpeningStockRevisionAccountingProcessorTest {

    private val ledgerPostingGate = mock(LedgerPostingGate::class.java)
    private val openingStockRevisionAccountingProcessor = OpeningStockRevisionAccountingProcessor(
        ledgerPostingGate, mock(LedgerPostingService::class.java)
    )
    private val sourceContext = EventSourceContext.LocationLevel(orgSchema = "org-a", locationSchema = "loc-1")

    private fun revisedEvent(revisedTotalCost: String, replacementTotalCost: String) = OpeningStockRevisedEvent(
        eventId = UUID.randomUUID(),
        sourceContext = sourceContext,
        timestamp = Instant.now(),
        correlationId = null,
        stockRevisionId = UUID.randomUUID(),
        stockRevisionReferenceNumber = "STRV000001",
        openingStockReferenceNumber = "OPST000001",
        revisedTotalCost = Money.of(BigDecimal(revisedTotalCost)),
        replacementTotalCost = Money.of(BigDecimal(replacementTotalCost)),
        postingDate = LocalDate.of(2026, 12, 2)
    )

    @Test
    fun `a higher total debits inventory and credits opening balance equity under the revision reference`() {
        val ledgerPostingRequest = openingStockRevisionAccountingProcessor.prepareLedgerRequest(
            revisedEvent("100.00", "130.00")
        )

        assertEquals("STRV000001", ledgerPostingRequest.sourceReferenceNumber)
        assertEquals(LedgerSourceType.OPENING_STOCK_REVISION, ledgerPostingRequest.sourceType)
        assertEquals(
            listOf(
                Triple(SystemAccount.INVENTORY.code, EntryType.DEBIT, BigDecimal("30.00")),
                Triple(SystemAccount.OPENING_BALANCE_EQUITY.code, EntryType.CREDIT, BigDecimal("30.00")),
            ),
            ledgerPostingRequest.entries.map { Triple(it.accountCode, it.entryType, it.amount.toBigDecimal()) }
        )
        assertTrue(ledgerPostingRequest.subledgerEntries.isEmpty())
    }

    @Test
    fun `a lower total reverses the legs`() {
        val ledgerPostingRequest = openingStockRevisionAccountingProcessor.prepareLedgerRequest(
            revisedEvent("130.00", "100.00")
        )

        assertEquals(
            listOf(
                Triple(SystemAccount.OPENING_BALANCE_EQUITY.code, EntryType.DEBIT, BigDecimal("30.00")),
                Triple(SystemAccount.INVENTORY.code, EntryType.CREDIT, BigDecimal("30.00")),
            ),
            ledgerPostingRequest.entries.map { Triple(it.accountCode, it.entryType, it.amount.toBigDecimal()) }
        )
    }

    @Test
    fun `a revision already posted is not processed again`() {
        val event = revisedEvent("100.00", "130.00")
        `when`(
            ledgerPostingGate.isPosted(sourceContext, "STRV000001", LedgerSourceType.OPENING_STOCK_REVISION)
        ).thenReturn(true)

        assertFalse(openingStockRevisionAccountingProcessor.shouldProcess(event))
    }

    @Test
    fun `a revision not yet posted is processed`() {
        assertTrue(openingStockRevisionAccountingProcessor.shouldProcess(revisedEvent("100.00", "130.00")))
    }
}
