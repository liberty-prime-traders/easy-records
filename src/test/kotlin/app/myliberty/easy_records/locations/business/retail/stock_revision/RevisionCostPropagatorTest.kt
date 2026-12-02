package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.delivery.api.ReplacementDeliveryLineDto
import org.junit.jupiter.api.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.UUID

class RevisionCostPropagatorTest {

    private val stockRevisionHandlerForKafka = mock(StockRevisionHandlerForKafka::class.java)
    private val consumerCostRestatementPropagator = mock(ConsumerCostRestatementPropagator::class.java)
    private val revisionCostPropagator = RevisionCostPropagator(
        stockRevisionHandlerForKafka, consumerCostRestatementPropagator
    )

    @Test
    fun `the delivery's own ledger event is published before any consumer is restated`() {
        val purchaseId = UUID.randomUUID()
        val stockRevision = StockRevisionEntity(
            sourceType = StockRevisionSourceType.DELIVERY_LINE,
            sourceReferenceNumber = "DELN2",
            revisedStockEntryId = UUID.randomUUID(),
            replacementStockEntryId = UUID.randomUUID(),
            reason = "Miscounted",
        )
        val stockRevisionOutcome = StockRevisionOutcome(stockRevision, emptyList())
        val replacementLine = ReplacementDeliveryLineDto(
            deliveryReferenceNumber = "DEL1",
            revisedLineReferenceNumber = "DELN1",
            replacementLineReferenceNumber = "DELN2",
            purchaseLineId = UUID.randomUUID(),
            userProvidedQuantityDelivered = BigDecimal("4"),
            unitCost = BigDecimal("6.50"),
            unitId = UUID.randomUUID(),
            storageUnitsPerUserProvidedUnit = 12L,
            revisedLineTotal = BigDecimal("100.00"),
            replacementLineTotal = BigDecimal("26.00"),
        )

        revisionCostPropagator.propagate(stockRevisionOutcome, purchaseId, replacementLine)

        val ordered = inOrder(stockRevisionHandlerForKafka, consumerCostRestatementPropagator)
        ordered.verify(stockRevisionHandlerForKafka).publish(
            stockRevision, purchaseId, BigDecimal("100.00"), BigDecimal("26.00")
        )
        ordered.verify(consumerCostRestatementPropagator).propagate(stockRevisionOutcome)
    }
}
