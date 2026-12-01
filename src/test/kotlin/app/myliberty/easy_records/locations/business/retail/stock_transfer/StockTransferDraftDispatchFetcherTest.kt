package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class StockTransferDraftDispatchFetcherTest {

    private val orderReferenceNumber = "ORD-1"
    private val stockTransferDispatchRepository = mock(StockTransferDispatchRepository::class.java)
    private val stockTransferDraftDispatchFetcher = StockTransferDraftDispatchFetcher(stockTransferDispatchRepository)

    @Test
    fun `a transfer with no dispatch has no draft to act on`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber)
        }

        assertEquals("Dispatch not found for order ORD-1", refusal.message)
    }

    @Test
    fun `a dispatch that is already dispatched cannot be edited as a draft`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)).thenReturn(
            StockTransferDispatchEntity(orderReferenceNumber, StockTransferStatus.DISPATCHED)
        )

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber)
        }

        assertEquals("Operation only allowed in DRAFT status. Current: DISPATCHED", refusal.message)
    }

    @Test
    fun `a draft dispatch is returned for editing`() {
        val draft = StockTransferDispatchEntity(orderReferenceNumber, StockTransferStatus.DRAFT)
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)).thenReturn(draft)

        assertSame(draft, stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber))
    }
}
