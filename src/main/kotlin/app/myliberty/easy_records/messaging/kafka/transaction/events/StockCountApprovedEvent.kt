package app.myliberty.easy_records.messaging.kafka.transaction.events

import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountType
import app.myliberty.easy_records.messaging.kafka.common.EventSourceContext
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

data class StockCountApprovedEvent(
    override val eventId: UUID,
    override val sourceContext: EventSourceContext.LocationLevel,
    override val timestamp: Instant,
    override val correlationId: UUID?,
    val stockCountId: UUID,
    val stockCountReferenceNumber: String,
    val countType: StockCountType,
    val approvedBy: UUID,
    val approvedAt: OffsetDateTime
) : TransactionEvent() {
    override val sourceDocumentId: UUID = stockCountId
}
