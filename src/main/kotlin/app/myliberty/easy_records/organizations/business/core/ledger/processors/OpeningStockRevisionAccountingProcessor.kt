package app.myliberty.easy_records.organizations.business.core.ledger.processors

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionLedgerEntries
import app.myliberty.easy_records.messaging.kafka.transaction.events.OpeningStockRevisedEvent
import app.myliberty.easy_records.messaging.kafka.transaction.processors.AccountingEventProcessor
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerPostingRequest
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerPostingService
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerSourceType
import app.myliberty.easy_records.organizations.business.core.ledger.helpers.LedgerPostingGate
import org.springframework.stereotype.Service
import kotlin.reflect.KClass

@Service
class OpeningStockRevisionAccountingProcessor(
    private val ledgerPostingGate: LedgerPostingGate,
    ledgerPostingService: LedgerPostingService
) : AccountingEventProcessor<OpeningStockRevisedEvent>(ledgerPostingService) {

    override val eventType: KClass<OpeningStockRevisedEvent> = OpeningStockRevisedEvent::class

    override val idempotencyConstraintName: String get() = ledgerPostingGate.idempotencyConstraintName()

    @TransactionalOnOrganizationSchema(readOnly = true)
    override fun shouldProcess(event: OpeningStockRevisedEvent): Boolean =
        ledgerPostingGate.isPosted(
            event.sourceContext, event.stockRevisionReferenceNumber, LedgerSourceType.OPENING_STOCK_REVISION
        ).not()

    override fun prepareLedgerRequest(event: OpeningStockRevisedEvent): LedgerPostingRequest =
        LedgerPostingRequest(
            sourceReferenceNumber = event.stockRevisionReferenceNumber,
            sourceType = LedgerSourceType.OPENING_STOCK_REVISION,
            postingDate = event.postingDate,
            entries = RevisionLedgerEntries.openingStockRevision(
                event.revisedTotalCost.toBigDecimal(), event.replacementTotalCost.toBigDecimal()
            ),
            subledgerEntries = emptyList()
        )
}
