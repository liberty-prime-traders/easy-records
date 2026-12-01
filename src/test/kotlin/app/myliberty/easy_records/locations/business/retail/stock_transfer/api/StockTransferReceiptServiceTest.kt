package app.myliberty.easy_records.locations.business.retail.stock_transfer.api

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.core.lock.api.EntityAdvisoryLock
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferReceiptLineStockRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferReceiptStockUpdater
import app.myliberty.easy_records.locations.business.retail.stock_transfer.DispatchWithLines
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptCompletedHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferReceiptStatus
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferOrderLocker
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferResponseAssembler
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferSchemaGateway
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDataFetcher
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDomainDto
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderService
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferPerspective
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferSummaryDto
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.argThat
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import app.myliberty.easy_records.support.anyNonNull
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferReceiptServiceTest {

    private val orderId = UUID.randomUUID()
    private val sourceLocationId = UUID.randomUUID()
    private val receiptId = UUID.randomUUID()
    private val orgProductId = UUID.randomUUID()
    private val destinationLocationProductId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val orderReferenceNumber = "ORD-1"
    private val receiptReferenceNumber = "RCP-1"
    private val dispatchReferenceNumber = "DISPATCH-1"
    private val sourceSchema = "loc-source"

    private val stockTransferOrderService = mock(StockTransferOrderService::class.java)
    private val stockTransferOrderDataFetcher = mock(StockTransferOrderDataFetcher::class.java)
    private val stockTransferReceiptRepository = mock(StockTransferReceiptRepository::class.java)
    private val stockTransferReceiptLineRepository = mock(StockTransferReceiptLineRepository::class.java)
    private val stockTransferResponseAssembler = mock(StockTransferResponseAssembler::class.java)
    private val stockTransferSchemaGateway = mock(StockTransferSchemaGateway::class.java)
    private val stockTransferReceiptStockUpdater = mock(StockTransferReceiptStockUpdater::class.java)
    private val stockTransferReceiptCompletedHandlerForKafka =
        mock(StockTransferReceiptCompletedHandlerForKafka::class.java)
    private val entityAdvisoryLock = mock(EntityAdvisoryLock::class.java)
    private val stockTransferOrderLocker = StockTransferOrderLocker(stockTransferOrderDataFetcher, entityAdvisoryLock)
    private val locationService = mock(LocationService::class.java)
    private val stockTransferReceiptService = StockTransferReceiptService(
        stockTransferOrderService = stockTransferOrderService,
        stockTransferOrderDataFetcher = stockTransferOrderDataFetcher,
        stockTransferReceiptRepository = stockTransferReceiptRepository,
        stockTransferReceiptLineRepository = stockTransferReceiptLineRepository,
        stockTransferResponseAssembler = stockTransferResponseAssembler,
        stockTransferSchemaGateway = stockTransferSchemaGateway,
        locationProductDataFetcher = mock(LocationProductDataFetcher::class.java),
        stockTransferReceiptCompletedHandlerForKafka = stockTransferReceiptCompletedHandlerForKafka,
        stockTransferReceiptStockUpdater = stockTransferReceiptStockUpdater,
        stockTransferOrderLocker = stockTransferOrderLocker,
        locationService = locationService
    )

    @BeforeEach
    fun setUpDestinationSession() {
        SessionContextProvider.setSession(
            SessionContext(location = LocationSession(UUID.randomUUID(), "loc-destination", "UTC"))
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun order(status: StockTransferStatus) = StockTransferOrderDomainDto(
        id = orderId,
        referenceNumber = orderReferenceNumber,
        sourceLocationId = sourceLocationId,
        destinationLocationId = UUID.randomUUID(),
        status = status,
        notes = null,
        lineCount = 1,
        totalDispatchedCost = BigDecimal("10.0000"),
        dispatchedAt = OffsetDateTime.now(),
        dispatchedByName = null,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now()
    )

    private fun receipt(status: StockTransferReceiptStatus) = StockTransferReceiptEntity(
        stockTransferOrderRef = orderReferenceNumber,
        receivedById = UUID.randomUUID(),
        receivedAt = OffsetDateTime.now(),
        status = status
    ).also {
        it.id = receiptId
        it.referenceNumber = receiptReferenceNumber
    }

    private fun receiptResponse() = StockTransferResponse(
        summary = StockTransferSummaryDto(
            referenceNumber = orderReferenceNumber,
            sourceLocationName = null,
            destinationLocationName = null,
            status = StockTransferStatus.DISPATCHED,
            lineCount = null,
            totalDispatchedCost = null,
            dispatchedAt = null,
            dispatchedBy = null,
            notes = null
        ),
        dispatch = StockTransferDispatchResponseDto(
            id = UUID.randomUUID(),
            referenceNumber = dispatchReferenceNumber,
            status = StockTransferStatus.DISPATCHED,
            dispatchedById = null,
            dispatchedAt = null,
            notes = null,
            lines = emptyList()
        ),
        receipt = null,
        perspective = StockTransferPerspective.INCOMING
    )

    private fun dispatchLine() = StockTransferDispatchLineEntity(
        stockTransferDispatchId = UUID.randomUUID(),
        orgProductId = orgProductId,
        locationProductId = UUID.randomUUID(),
        wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
        storageQuantityDispatched = BigDecimal("36.0000"),
        unitId = unitId,
        unitCost = BigDecimal("2.7777777778"),
        costDispatched = BigDecimal("10.0000"),
        storageUnitsPerUserProvidedUnit = 18L
    ).also { it.referenceNumber = "DL-1" }

    private fun expectedReceiptLineRequest() = StockTransferReceiptLineStockRequest(
        dispatchLineReferenceNumber = "DL-1",
        orgProductId = orgProductId,
        wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
        storageQuantityDispatched = BigDecimal("36.0000"),
        costDispatched = BigDecimal("10.0000"),
        unitId = unitId,
        storageUnitsPerUserProvidedUnit = 18L
    )

    private fun givenReceiptBelongsToOrder() {
        `when`(stockTransferReceiptRepository.findStockTransferOrderRefByReferenceNumber(receiptReferenceNumber))
            .thenReturn(orderReferenceNumber)
    }

    private fun givenOrderWithOneDispatchLine(
        orderStatus: StockTransferStatus = StockTransferStatus.DISPATCHED,
        dispatchStatus: StockTransferStatus = StockTransferStatus.DISPATCHED
    ) {
        givenReceiptBelongsToOrder()
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(orderStatus))
        `when`(locationService.getSchemaByLocationId(sourceLocationId)).thenReturn(sourceSchema)
        `when`(stockTransferSchemaGateway.readDispatchAndLines(orderReferenceNumber)).thenReturn(
            DispatchWithLines(
                StockTransferDispatchEntity(orderReferenceNumber, dispatchStatus)
                    .also { it.referenceNumber = dispatchReferenceNumber },
                listOf(dispatchLine())
            )
        )
        `when`(stockTransferReceiptRepository.findByReferenceNumber(receiptReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.PENDING))
    }

    private fun givenReceiptLinesConfirmed(vararg dispatchLineReferences: String) {
        `when`(stockTransferReceiptLineRepository.findByStockTransferReceiptId(receiptId)).thenReturn(
            dispatchLineReferences.map {
                StockTransferReceiptLineEntity(receiptId, it, destinationLocationProductId, BigDecimal("36.0000"))
            }
        )
    }

    @Test
    fun `completing a fully confirmed receipt credits the destination, completes both sides and publishes the event`() {
        givenOrderWithOneDispatchLine()
        givenReceiptLinesConfirmed("DL-1")

        stockTransferReceiptService.completeTransfer(receiptReferenceNumber)

        val inOrder = inOrder(
            entityAdvisoryLock, stockTransferReceiptStockUpdater, stockTransferReceiptRepository,
            stockTransferSchemaGateway, stockTransferOrderService, stockTransferReceiptCompletedHandlerForKafka
        )
        inOrder.verify(entityAdvisoryLock).acquire(LockNamespaces.STOCK_TRANSFER_ORDER, orderId)
        inOrder.verify(stockTransferReceiptStockUpdater)
            .recordTransferReceipt(dispatchReferenceNumber, listOf(expectedReceiptLineRequest()))
        inOrder.verify(stockTransferReceiptRepository).save(
            argThat<StockTransferReceiptEntity> { it.status == StockTransferReceiptStatus.COMPLETED }
        )
        inOrder.verify(stockTransferSchemaGateway).markDispatchCompleted(orderReferenceNumber)
        inOrder.verify(stockTransferOrderService).updateStatusToCompleted(orderReferenceNumber)
        inOrder.verify(stockTransferReceiptCompletedHandlerForKafka).publish(
            receiptId, orderReferenceNumber, dispatchReferenceNumber, receiptReferenceNumber,
            Money.of(BigDecimal("10.0000"))
        )
    }

    @Test
    fun `a transfer whose order and dispatch completed but whose credit never committed is credited on retry`() {
        givenOrderWithOneDispatchLine(StockTransferStatus.COMPLETED, StockTransferStatus.COMPLETED)
        givenReceiptLinesConfirmed("DL-1")

        stockTransferReceiptService.completeTransfer(receiptReferenceNumber)

        verify(stockTransferReceiptStockUpdater)
            .recordTransferReceipt(dispatchReferenceNumber, listOf(expectedReceiptLineRequest()))
        verify(stockTransferReceiptCompletedHandlerForKafka).publish(
            receiptId, orderReferenceNumber, dispatchReferenceNumber, receiptReferenceNumber,
            Money.of(BigDecimal("10.0000"))
        )
    }

    @Test
    fun `a dispatch cancelled under a still-dispatched order refuses completion and credits nothing`() {
        givenOrderWithOneDispatchLine(StockTransferStatus.DISPATCHED, StockTransferStatus.CANCELLED)
        givenReceiptLinesConfirmed("DL-1")

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `a transfer that is completed on every side cannot be completed twice`() {
        givenOrderWithOneDispatchLine(StockTransferStatus.COMPLETED, StockTransferStatus.COMPLETED)
        `when`(stockTransferReceiptRepository.findByReferenceNumber(receiptReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.COMPLETED))

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `completing a receipt with an unconfirmed dispatch line throws and credits nothing`() {
        givenOrderWithOneDispatchLine()
        givenReceiptLinesConfirmed()

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `completing a transfer that was cancelled while waiting for the order lock throws and credits nothing`() {
        givenReceiptBelongsToOrder()
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED), order(StockTransferStatus.CANCELLED))

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `the order status is read again after the order lock is taken`() {
        givenReceiptBelongsToOrder()
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED), order(StockTransferStatus.CANCELLED))

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        val inOrder = inOrder(stockTransferOrderDataFetcher, entityAdvisoryLock)
        inOrder.verify(stockTransferOrderDataFetcher).getByReferenceNumber(orderReferenceNumber)
        inOrder.verify(entityAdvisoryLock).acquire(LockNamespaces.STOCK_TRANSFER_ORDER, orderId)
        inOrder.verify(stockTransferOrderDataFetcher).getByReferenceNumber(orderReferenceNumber)
    }

    @Test
    fun `completing a receipt that is already completed throws and credits nothing`() {
        givenReceiptBelongsToOrder()
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))
        `when`(stockTransferReceiptRepository.findByReferenceNumber(receiptReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.COMPLETED))

        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `completing an unknown receipt throws before any lock is taken`() {
        assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        verifyNoInteractions(entityAdvisoryLock)
    }

    @Test
    fun `completing a transfer whose receipt cannot be found by its reference is refused and credits nothing`() {
        givenOrderWithOneDispatchLine()
        `when`(stockTransferReceiptRepository.findByReferenceNumber(receiptReferenceNumber)).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        assertEquals("Receipt RCP-1 not found", refusal.message)
        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `confirming a line on a transfer that is not dispatched is refused and no receipt line is written`() {
        givenOrderWithOneDispatchLine(orderStatus = StockTransferStatus.DRAFT)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.confirmLine(orderReferenceNumber, "DL-1")
        }

        assertEquals("Can only confirm lines on a DISPATCHED transfer. Current: DRAFT", refusal.message)
        verify(stockTransferReceiptLineRepository, never()).save(anyNonNull<StockTransferReceiptLineEntity>())
    }

    @Test
    fun `unconfirming a line on a transfer with no receipt is refused`() {
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.unconfirmLine(orderReferenceNumber, "DL-1")
        }

        assertEquals("No receipt found for order ORD-1", refusal.message)
        verify(stockTransferReceiptLineRepository, never()).delete(anyNonNull<StockTransferReceiptLineEntity>())
    }

    @Test
    fun `unconfirming a line on a completed receipt is refused and the line is kept`() {
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))
        `when`(stockTransferReceiptRepository.findByStockTransferOrderRef(orderReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.COMPLETED))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.unconfirmLine(orderReferenceNumber, "DL-1")
        }

        assertEquals("Cannot unconfirm lines on a completed receipt", refusal.message)
        verify(stockTransferReceiptLineRepository, never()).delete(anyNonNull<StockTransferReceiptLineEntity>())
    }

    @Test
    fun `unconfirming a dispatch line that was never confirmed is refused`() {
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))
        `when`(stockTransferReceiptRepository.findByStockTransferOrderRef(orderReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.PENDING))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.unconfirmLine(orderReferenceNumber, "DL-1")
        }

        assertEquals("Receipt line for dispatch line DL-1 not found", refusal.message)
        verify(stockTransferReceiptLineRepository, never()).delete(anyNonNull<StockTransferReceiptLineEntity>())
    }

    @Test
    fun `unconfirming a confirmed dispatch line deletes only that receipt line`() {
        val confirmedLine =
            StockTransferReceiptLineEntity(receiptId, "DL-1", destinationLocationProductId, BigDecimal("36.0000"))
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))
        `when`(stockTransferReceiptRepository.findByStockTransferOrderRef(orderReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.PENDING))
        `when`(stockTransferReceiptLineRepository.findByStockTransferDispatchLineRef("DL-1")).thenReturn(confirmedLine)
        val expectedResponse = receiptResponse()
        `when`(stockTransferResponseAssembler.buildDispatchAndReceipt(anyNonNull(), anyNonNull(), anyNonNull()))
            .thenReturn(expectedResponse)

        val result = stockTransferReceiptService.unconfirmLine(orderReferenceNumber, "DL-1")

        assertSame(expectedResponse, result)
        verify(stockTransferReceiptLineRepository).delete(confirmedLine)
    }

    @Test
    fun `completing a transfer whose order is not dispatched is refused before any lock is taken`() {
        givenReceiptBelongsToOrder()
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DRAFT))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        assertEquals("Can only complete a DISPATCHED transfer. Current: DRAFT", refusal.message)
        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `completing a transfer whose dispatch was cancelled is refused and credits nothing`() {
        givenOrderWithOneDispatchLine(dispatchStatus = StockTransferStatus.CANCELLED)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        assertEquals(
            "The dispatch of transfer ORD-1 was cancelled, so it cannot be completed",
            refusal.message
        )
        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }

    @Test
    fun `completing a transfer with an unconfirmed dispatch line is refused and credits nothing`() {
        givenOrderWithOneDispatchLine()
        givenReceiptLinesConfirmed()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        assertEquals("Cannot complete transfer #ORD-1: 1 dispatch line(s) not yet confirmed", refusal.message)
        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
        verify(stockTransferReceiptRepository, never()).save(anyNonNull<StockTransferReceiptEntity>())
    }

    @Test
    fun `completing a receipt that is already completed is refused and credits nothing`() {
        givenOrderWithOneDispatchLine()
        `when`(stockTransferReceiptRepository.findByReferenceNumber(receiptReferenceNumber))
            .thenReturn(receipt(StockTransferReceiptStatus.COMPLETED))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptService.completeTransfer(receiptReferenceNumber)
        }

        assertEquals("Receipt is already COMPLETED", refusal.message)
        verifyNoInteractions(stockTransferReceiptStockUpdater, stockTransferReceiptCompletedHandlerForKafka)
    }
}
