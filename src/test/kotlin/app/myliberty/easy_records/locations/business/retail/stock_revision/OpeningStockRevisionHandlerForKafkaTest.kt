package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.stock.api.read.StockEntryFetcher
import app.myliberty.easy_records.messaging.kafka.transaction.events.OpeningStockRevisedEvent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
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
import java.util.Optional
import java.util.UUID

class OpeningStockRevisionHandlerForKafkaTest {

    private val stockRevisionRepository = mock(StockRevisionRepository::class.java)
    private val stockEntryFetcher = mock(StockEntryFetcher::class.java)
    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val openingStockRevisionHandlerForKafka = OpeningStockRevisionHandlerForKafka(
        stockRevisionRepository, stockEntryFetcher, eventPublisher
    )

    private val stockRevision = StockRevisionEntity(
        sourceType = StockRevisionSourceType.OPENING_STOCK,
        sourceReferenceNumber = "OPST000001",
        revisedStockEntryId = UUID.randomUUID(),
        replacementStockEntryId = UUID.randomUUID(),
        reason = "Recounted"
    ).also {
        it.id = UUID.randomUUID()
        it.referenceNumber = "STRV000001"
    }

    @BeforeEach
    fun setSession() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `an unchanged total cost publishes nothing`() {
        openingStockRevisionHandlerForKafka.publish(stockRevision, BigDecimal("50.00"), BigDecimal("50.00"))

        verify(eventPublisher, never()).publishEvent(any(Any::class.java) ?: Any())
    }

    @Test
    fun `a changed total cost publishes the revision with both totals`() {
        openingStockRevisionHandlerForKafka.publish(stockRevision, BigDecimal("50.00"), BigDecimal("80.00"))

        val eventCaptor = ArgumentCaptor.forClass(Any::class.java)
        verify(eventPublisher).publishEvent(eventCaptor.capture() ?: Any())
        val event = eventCaptor.value as OpeningStockRevisedEvent
        assertEquals("STRV000001", event.stockRevisionReferenceNumber)
        assertEquals("OPST000001", event.openingStockReferenceNumber)
        assertEquals(BigDecimal("50.00"), event.revisedTotalCost.toBigDecimal())
        assertEquals(BigDecimal("80.00"), event.replacementTotalCost.toBigDecimal())
    }

    @Test
    fun `a reissue rebuilds the event from the batch costs of both layers`() {
        `when`(stockRevisionRepository.findById(stockRevision.id!!)).thenReturn(Optional.of(stockRevision))
        `when`(
            stockEntryFetcher.getBatchCosts(listOf(stockRevision.revisedStockEntryId, stockRevision.replacementStockEntryId))
        ).thenReturn(
            mapOf(
                stockRevision.revisedStockEntryId to BigDecimal("50.00"),
                stockRevision.replacementStockEntryId to BigDecimal("80.00"),
            )
        )

        openingStockRevisionHandlerForKafka.reissue(stockRevision.id!!)

        val eventCaptor = ArgumentCaptor.forClass(Any::class.java)
        verify(eventPublisher).publishEvent(eventCaptor.capture() ?: Any())
        val event = eventCaptor.value as OpeningStockRevisedEvent
        assertEquals(BigDecimal("50.00"), event.revisedTotalCost.toBigDecimal())
        assertEquals(BigDecimal("80.00"), event.replacementTotalCost.toBigDecimal())
    }
}
