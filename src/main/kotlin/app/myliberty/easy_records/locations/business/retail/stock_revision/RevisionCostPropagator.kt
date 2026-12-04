package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.delivery.api.ReplacementDeliveryLineDto
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Component
@TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
class RevisionCostPropagator(
    private val stockRevisionHandlerForKafka: StockRevisionHandlerForKafka,
    private val consumerCostRestatementPropagator: ConsumerCostRestatementPropagator,
) {

    fun propagate(
        stockRevisionOutcome: StockRevisionOutcome,
        purchaseId: UUID,
        replacementLine: ReplacementDeliveryLineDto
    ) {
        stockRevisionHandlerForKafka.publish(
            stockRevisionOutcome.stockRevision,
            purchaseId,
            replacementLine.revisedLineTotal,
            replacementLine.replacementLineTotal
        )
        consumerCostRestatementPropagator.propagate(stockRevisionOutcome)
    }
}
