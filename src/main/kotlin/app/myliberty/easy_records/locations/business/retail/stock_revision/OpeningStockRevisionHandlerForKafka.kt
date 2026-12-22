package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock.api.read.StockEntryFetcher
import app.myliberty.easy_records.messaging.kafka.transaction.events.OpeningStockRevisedEvent
import app.myliberty.easy_records.util.business.Money
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockRevisionHandlerForKafka(
    stockRevisionRepository: StockRevisionRepository,
    private val stockEntryFetcher: StockEntryFetcher,
    private val eventPublisher: ApplicationEventPublisher
) : StockRevisionEventHandler(stockRevisionRepository) {

    override val eventType = OpeningStockRevisedEvent::class

    override fun republish(stockRevision: StockRevisionEntity) {
        val batchCosts = stockEntryFetcher.getBatchCosts(
            listOf(stockRevision.revisedStockEntryId, stockRevision.replacementStockEntryId)
        )
        publish(
            stockRevision,
            batchCosts.getValue(stockRevision.revisedStockEntryId),
            batchCosts.getValue(stockRevision.replacementStockEntryId)
        )
    }

    // An unchanged total cost moves no value, and the ledger rejects zero-amount entries.
    fun publish(stockRevision: StockRevisionEntity, revisedTotalCost: BigDecimal, replacementTotalCost: BigDecimal) {
        if (revisedTotalCost.compareTo(replacementTotalCost) == 0) return
        eventPublisher.publishEvent(
            OpeningStockRevisedEvent(
                eventId = UUID.randomUUID(),
                sourceContext = sourceContext(),
                timestamp = Instant.now(),
                correlationId = null,
                stockRevisionId = stockRevision.requiredId(),
                stockRevisionReferenceNumber = stockRevision.requiredReference(),
                openingStockReferenceNumber = stockRevision.sourceReferenceNumber,
                revisedTotalCost = Money.of(revisedTotalCost),
                replacementTotalCost = Money.of(replacementTotalCost),
                postingDate = postingDate()
            )
        )
    }
}
