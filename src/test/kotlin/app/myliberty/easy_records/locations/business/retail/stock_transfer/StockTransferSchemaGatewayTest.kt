package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferStockUpdater
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.exceptions.BlockedChangeException
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferSchemaGatewayTest {

    private val dispatchId = UUID.randomUUID()
    private val receiptId = UUID.randomUUID()
    private val stockTransferDispatchRepository = mock(StockTransferDispatchRepository::class.java)
    private val stockTransferDispatchLineRepository = mock(StockTransferDispatchLineRepository::class.java)
    private val stockTransferReceiptRepository = mock(StockTransferReceiptRepository::class.java)
    private val stockTransferReceiptLineRepository = mock(StockTransferReceiptLineRepository::class.java)
    private val reconciledTransferLineFetcher = mock(ReconciledTransferLineFetcher::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val stockTransferStockUpdater = mock(StockTransferStockUpdater::class.java)
    private val stockTransferSchemaGateway = StockTransferSchemaGateway(
        stockTransferDispatchRepository = stockTransferDispatchRepository,
        stockTransferDispatchLineRepository = stockTransferDispatchLineRepository,
        stockTransferReceiptRepository = stockTransferReceiptRepository,
        stockTransferReceiptLineRepository = stockTransferReceiptLineRepository,
        reconciledTransferLineFetcher = reconciledTransferLineFetcher,
        locationProductDataFetcher = locationProductDataFetcher,
        stockTransferStockUpdater = stockTransferStockUpdater
    )

    private val dispatch = StockTransferDispatchEntity("ORD-1", StockTransferStatus.DISPATCHED)
        .also {
            it.id = dispatchId
            it.referenceNumber = "DISPATCH-1"
            it.createdById = UUID.randomUUID()
            it.createdOn = OffsetDateTime.now()
        }

    private fun dispatchLine(reference: String) = StockTransferDispatchLineEntity(
        stockTransferDispatchId = dispatchId,
        orgProductId = UUID.randomUUID(),
        locationProductId = UUID.randomUUID(),
        wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
        storageQuantityDispatched = BigDecimal("36.0000"),
        unitId = UUID.randomUUID(),
        unitCost = BigDecimal("0.2777777778"),
        costDispatched = BigDecimal("10.0000"),
        storageUnitsPerUserProvidedUnit = 18L
    ).also { it.referenceNumber = reference }

    private fun givenDispatchWithLines(vararg lineReferences: String) {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-1")).thenReturn(dispatch)
        `when`(stockTransferDispatchLineRepository.findByStockTransferDispatchId(dispatchId))
            .thenReturn(lineReferences.map { dispatchLine(it) })
    }

    private fun receipt(status: StockTransferReceiptStatus) = StockTransferReceiptEntity(
        stockTransferOrderRef = "ORD-1",
        receivedById = UUID.randomUUID(),
        receivedAt = OffsetDateTime.now(),
        status = status,
        notes = "Checked"
    ).also { it.id = receiptId; it.referenceNumber = "RCP-1" }

    @Test
    fun `cancelling a dispatch restores every dispatch line first, then marks the dispatch cancelled`() {
        givenDispatchWithLines("DL-1", "DL-2")

        val dispatchReference = stockTransferSchemaGateway.cancelDispatch("ORD-1")

        assertEquals("DISPATCH-1", dispatchReference)
        val restoreThenSave = inOrder(stockTransferStockUpdater, stockTransferDispatchRepository)
        restoreThenSave.verify(stockTransferStockUpdater).restoreStockForLines("DISPATCH-1", listOf("DL-1", "DL-2"))
        restoreThenSave.verify(stockTransferDispatchRepository).save(dispatch)
        assertEquals(StockTransferStatus.CANCELLED, dispatch.status)
    }

    @Test
    fun `a restore that is blocked leaves the dispatch dispatched and saves nothing`() {
        givenDispatchWithLines("DL-1")
        doThrow(
            BlockedChangeException("blocked", listOf(BlockingProblem("DISPATCH-1", "reversed more than drawn", "blocked")))
        ).`when`(stockTransferStockUpdater).restoreStockForLines("DISPATCH-1", listOf("DL-1"))

        assertThrows(BlockedChangeException::class.java) { stockTransferSchemaGateway.cancelDispatch("ORD-1") }

        assertEquals(StockTransferStatus.DISPATCHED, dispatch.status)
        verify(stockTransferDispatchRepository, never()).save(dispatch)
    }

    @Test
    fun `a draft dispatch has no lines to restore and is simply cancelled`() {
        givenDispatchWithLines()

        stockTransferSchemaGateway.cancelDispatch("ORD-1")

        verify(stockTransferStockUpdater).restoreStockForLines("DISPATCH-1", emptyList())
        assertEquals(StockTransferStatus.CANCELLED, dispatch.status)
    }

    @Test
    fun `cancelling a transfer with no dispatch is refused before any stock is restored`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-9")).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferSchemaGateway.cancelDispatch("ORD-9")
        }

        assertEquals("Dispatch not found for order ORD-9", refusal.message)
        verify(stockTransferStockUpdater, never()).restoreStockForLines(anyNonNull(), anyNonNull())
    }

    @Test
    fun `reading the dispatch and lines of a transfer with no dispatch is refused`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-9")).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferSchemaGateway.readDispatchAndLines("ORD-9")
        }

        assertEquals("Dispatch not found for order ORD-9", refusal.message)
    }

    @Test
    fun `reading the dispatch and lines returns the dispatch with its lines`() {
        givenDispatchWithLines("DL-1", "DL-2")

        val dispatchWithLines = stockTransferSchemaGateway.readDispatchAndLines("ORD-1")

        assertEquals(dispatch, dispatchWithLines.dispatch)
        assertEquals(listOf("DL-1", "DL-2"), dispatchWithLines.lines.map { it.requiredReference() })
    }

    @Test
    fun `reading a dispatch line that does not exist is refused`() {
        `when`(stockTransferDispatchLineRepository.findByReferenceNumber("DL-9")).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferSchemaGateway.readDispatchLine("DL-9")
        }

        assertEquals("Dispatch line DL-9 not found", refusal.message)
    }

    @Test
    fun `reading the base units of the destination delegates to the product fetcher`() {
        val orgProductId = UUID.randomUUID()
        val baseUnitId = UUID.randomUUID()
        `when`(locationProductDataFetcher.getBaseUnitIdsByOrgProductIds(listOf(orgProductId)))
            .thenReturn(mapOf(orgProductId to baseUnitId))

        assertEquals(
            mapOf(orgProductId to baseUnitId),
            stockTransferSchemaGateway.readBaseUnitIdsByOrgProductId(listOf(orgProductId))
        )
    }

    @Test
    fun `a transfer with no receipt has no receipt snapshot`() {
        `when`(stockTransferReceiptRepository.findByStockTransferOrderRef("ORD-1")).thenReturn(null)

        assertNull(stockTransferSchemaGateway.readReceiptSnapshot("ORD-1"))
    }

    @Test
    fun `a receipt snapshot lists the dispatch lines already confirmed on it`() {
        `when`(stockTransferReceiptRepository.findByStockTransferOrderRef("ORD-1"))
            .thenReturn(receipt(StockTransferReceiptStatus.PENDING))
        `when`(stockTransferReceiptLineRepository.findByStockTransferReceiptId(receiptId)).thenReturn(
            listOf(
                StockTransferReceiptLineEntity(receiptId, "DL-1", UUID.randomUUID(), BigDecimal("36.0000")),
                StockTransferReceiptLineEntity(receiptId, "DL-2", UUID.randomUUID(), BigDecimal("36.0000"))
            )
        )

        val snapshot = stockTransferSchemaGateway.readReceiptSnapshot("ORD-1")!!

        assertEquals(receiptId, snapshot.id)
        assertEquals("RCP-1", snapshot.referenceNumber)
        assertEquals(StockTransferReceiptStatus.PENDING, snapshot.status)
        assertEquals("Checked", snapshot.notes)
        assertEquals(setOf("DL-1", "DL-2"), snapshot.confirmedDispatchLineReferenceNumbers)
    }

    @Test
    fun `a draft transfer is built from its draft lines`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-1")).thenReturn(dispatch)
        `when`(reconciledTransferLineFetcher.draftLines(dispatchId)).thenReturn(emptyList())

        val built = stockTransferSchemaGateway.buildDispatchWithLines("ORD-1", isDraft = true, confirmedDispatchLineReferenceNumbers = emptySet())

        assertEquals("DISPATCH-1", built.dispatch.referenceNumber)
        verify(reconciledTransferLineFetcher).draftLines(dispatchId)
        verify(reconciledTransferLineFetcher, never()).dispatchLines(anyNonNull(), anyNonNull())
    }

    @Test
    fun `a dispatched transfer is built from its dispatch lines with the receipt's confirmations`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-1")).thenReturn(dispatch)
        `when`(reconciledTransferLineFetcher.dispatchLines(dispatchId, setOf("DL-1"))).thenReturn(emptyList())

        stockTransferSchemaGateway.buildDispatchWithLines("ORD-1", isDraft = false, confirmedDispatchLineReferenceNumbers = setOf("DL-1"))

        verify(reconciledTransferLineFetcher).dispatchLines(dispatchId, setOf("DL-1"))
        verify(reconciledTransferLineFetcher, never()).draftLines(anyNonNull())
    }

    @Test
    fun `building a transfer with no dispatch is refused`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-9")).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferSchemaGateway.buildDispatchWithLines("ORD-9", isDraft = true, confirmedDispatchLineReferenceNumbers = emptySet())
        }

        assertEquals("Dispatch not found for order ORD-9", refusal.message)
    }

    @Test
    fun `marking the dispatch completed sets its status and saves it`() {
        val completing = StockTransferDispatchEntity("ORD-1", StockTransferStatus.DISPATCHED)
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-1")).thenReturn(completing)

        stockTransferSchemaGateway.markDispatchCompleted("ORD-1")

        assertEquals(StockTransferStatus.COMPLETED, completing.status)
        verify(stockTransferDispatchRepository).save(completing)
    }

    @Test
    fun `marking a missing dispatch completed does nothing`() {
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef("ORD-9")).thenReturn(null)

        stockTransferSchemaGateway.markDispatchCompleted("ORD-9")

        verify(stockTransferDispatchRepository, never()).save(anyNonNull())
    }
}
