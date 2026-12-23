package app.myliberty.easy_records.locations.business.retail.stock_count

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountType
import app.myliberty.easy_records.messaging.kafka.common.EventSourceContext
import app.myliberty.easy_records.messaging.kafka.transaction.EventReissueHandler
import app.myliberty.easy_records.messaging.kafka.transaction.events.StockCountApprovedEvent
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class StockCountApprovedHandlerForKafka(
    private val stockCountRepository: StockCountRepository,
    private val eventPublisher: ApplicationEventPublisher
) : EventReissueHandler {

    override val eventType = StockCountApprovedEvent::class

    override fun reissue(sourceDocumentId: UUID) {
        val stockCount = stockCountRepository.findById(sourceDocumentId)
            .orElseThrow { LibertyGenericException("Stock count $sourceDocumentId not found") }
        val countType = stockCount.countType
            ?: throw LibertyGenericException("Stock count ${stockCount.requiredReference()} has no count type")
        publish(stockCount, countType)
    }

    fun publish(stockCount: StockCountEntity, countType: StockCountType) {
        eventPublisher.publishEvent(
            StockCountApprovedEvent(
                eventId = UUID.randomUUID(),
                sourceContext = EventSourceContext.LocationLevel(
                    orgSchema = SessionContextProvider.getOrganizationSchema(),
                    locationSchema = SessionContextProvider.getLocationSchema()
                ),
                timestamp = Instant.now(),
                correlationId = null,
                stockCountId = requireNotNull(stockCount.id),
                stockCountReferenceNumber = stockCount.requiredReference(),
                countType = countType,
                approvedBy = SessionContextProvider.getUserId(),
                approvedAt = DateTimes.Offset.Now.organization()
            )
        )
    }
}
