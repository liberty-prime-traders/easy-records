package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.messaging.kafka.transaction.events.StockTransferReceiptCompletedEvent
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDataFetcher
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDomainDto
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class StockTransferReceiptCompletedHandlerForKafkaTest {

    private val receiptId = UUID.randomUUID()
    private val orderId = UUID.randomUUID()
    private val sourceLocationId = UUID.randomUUID()
    private val orderReferenceNumber = "ORD-1"
    private val receiptReferenceNumber = "RCP-1"

    private val stockTransferReceiptRepository = mock(StockTransferReceiptRepository::class.java)
    private val stockTransferSchemaGateway = mock(StockTransferSchemaGateway::class.java)
    private val stockTransferOrderDataFetcher = mock(StockTransferOrderDataFetcher::class.java)
    private val locationService = mock(LocationService::class.java)
    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val stockTransferReceiptCompletedHandlerForKafka = StockTransferReceiptCompletedHandlerForKafka(
        stockTransferReceiptRepository,
        stockTransferSchemaGateway,
        stockTransferOrderDataFetcher,
        locationService,
        eventPublisher
    )

    @BeforeEach
    fun setUpSession() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(UUID.randomUUID(), "org-a", "UTC"),
                location = LocationSession(UUID.randomUUID(), "loc-destination", "UTC")
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun order() = StockTransferOrderDomainDto(
        id = orderId,
        referenceNumber = orderReferenceNumber,
        sourceLocationId = sourceLocationId,
        destinationLocationId = UUID.randomUUID(),
        status = StockTransferStatus.COMPLETED,
        notes = null,
        lineCount = 1,
        totalDispatchedCost = BigDecimal("10.0000"),
        dispatchedAt = OffsetDateTime.now(),
        dispatchedByName = null,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now()
    )

    @Test
    fun `reissuing an unknown receipt is refused before any event is published`() {
        `when`(stockTransferReceiptRepository.findById(receiptId)).thenReturn(Optional.empty())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferReceiptCompletedHandlerForKafka.reissue(receiptId)
        }

        assertEquals("Stock transfer receipt $receiptId not found", refusal.message)
    }

    @Test
    fun `reissuing a completed receipt publishes the completion with the dispatch read from the source location`() {
        val receipt = StockTransferReceiptEntity(
            stockTransferOrderRef = orderReferenceNumber,
            receivedById = UUID.randomUUID(),
            receivedAt = OffsetDateTime.now(),
            status = StockTransferReceiptStatus.COMPLETED
        ).also { it.id = receiptId; it.referenceNumber = receiptReferenceNumber }
        `when`(stockTransferReceiptRepository.findById(receiptId)).thenReturn(Optional.of(receipt))
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber)).thenReturn(order())
        `when`(locationService.getSchemaByLocationId(sourceLocationId)).thenReturn("loc-source")
        `when`(stockTransferSchemaGateway.readDispatchAndLines(orderReferenceNumber)).thenReturn(
            DispatchWithLines(
                StockTransferDispatchEntity(orderReferenceNumber, StockTransferStatus.COMPLETED)
                    .also { it.referenceNumber = "DISPATCH-1" },
                emptyList()
            )
        )

        stockTransferReceiptCompletedHandlerForKafka.reissue(receiptId)

        val event = publishedEvent()
        assertEquals(receiptId, event.sourceDocumentId)
        assertEquals(orderReferenceNumber, event.orderReferenceNumber)
        assertEquals("DISPATCH-1", event.dispatchReferenceNumber)
        assertEquals(receiptReferenceNumber, event.receiptReferenceNumber)
        assertEquals(Money.of(BigDecimal("10.0000")), event.totalCost)
    }

    private fun publishedEvent(): StockTransferReceiptCompletedEvent {
        val captor = ArgumentCaptor.forClass(Any::class.java)
        verify(eventPublisher).publishEvent(captor.capture())
        return captor.value as StockTransferReceiptCompletedEvent
    }
}
