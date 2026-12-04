package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.messaging.kafka.transaction.events.StockTransferCancelledEvent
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
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferCancelledHandlerForKafkaTest {

    private val orderId = UUID.randomUUID()
    private val orderReferenceNumber = "ORD-1"

    private val stockTransferDispatchRepository = mock(StockTransferDispatchRepository::class.java)
    private val stockTransferOrderDataFetcher = mock(StockTransferOrderDataFetcher::class.java)
    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val stockTransferCancelledHandlerForKafka = StockTransferCancelledHandlerForKafka(
        stockTransferDispatchRepository, stockTransferOrderDataFetcher, eventPublisher
    )

    @BeforeEach
    fun setUpSession() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(UUID.randomUUID(), "org-a", "UTC"),
                location = LocationSession(UUID.randomUUID(), "loc-source", "UTC")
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
        sourceLocationId = UUID.randomUUID(),
        destinationLocationId = UUID.randomUUID(),
        status = StockTransferStatus.CANCELLED,
        notes = null,
        lineCount = 1,
        totalDispatchedCost = BigDecimal("10.0000"),
        dispatchedAt = OffsetDateTime.now(),
        dispatchedByName = null,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now()
    )

    @Test
    fun `reissuing a cancelled transfer with no dispatch to cancel is refused and publishes nothing`() {
        `when`(stockTransferOrderDataFetcher.getById(orderId)).thenReturn(order())
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)).thenReturn(null)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferCancelledHandlerForKafka.reissue(orderId)
        }

        assertEquals("Dispatch not found for order ORD-1", refusal.message)
        verify(eventPublisher, never()).publishEvent(any())
    }

    @Test
    fun `reissuing a cancelled transfer publishes its cancellation with the dispatch reference and cost`() {
        `when`(stockTransferOrderDataFetcher.getById(orderId)).thenReturn(order())
        `when`(stockTransferDispatchRepository.findByStockTransferOrderRef(orderReferenceNumber)).thenReturn(
            StockTransferDispatchEntity(orderReferenceNumber, StockTransferStatus.CANCELLED)
                .also { it.referenceNumber = "DISPATCH-1" }
        )

        stockTransferCancelledHandlerForKafka.reissue(orderId)

        val event = publishedEvent()
        assertEquals(orderId, event.sourceDocumentId)
        assertEquals(orderReferenceNumber, event.orderReferenceNumber)
        assertEquals("DISPATCH-1", event.dispatchReferenceNumber)
        assertEquals(Money.of(BigDecimal("10.0000")), event.totalCost)
    }

    private fun publishedEvent(): StockTransferCancelledEvent {
        val captor = ArgumentCaptor.forClass(Any::class.java)
        verify(eventPublisher).publishEvent(captor.capture())
        return captor.value as StockTransferCancelledEvent
    }
}
