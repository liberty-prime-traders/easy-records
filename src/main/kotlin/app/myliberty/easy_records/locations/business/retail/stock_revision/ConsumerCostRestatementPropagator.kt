package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleCostRestater
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleLineCostChange
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentCostChange
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentCostRestater
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation

// Runs after the revision's own ledger event is published, so restatement postings follow it.
@Component
@TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
class ConsumerCostRestatementPropagator(
    private val saleCostRestater: SaleCostRestater,
    private val stockAdjustmentCostRestater: StockAdjustmentCostRestater,
    private val saleCostRestatementHandlerForKafka: SaleCostRestatementHandlerForKafka,
    private val stockAdjustmentRestatementHandlerForKafka: StockAdjustmentRestatementHandlerForKafka,
) {

    fun propagate(stockRevisionOutcome: StockRevisionOutcome) {
        val stockRevision = stockRevisionOutcome.stockRevision
        val consumerCostChanges = stockRevisionOutcome.consumerCostChanges
        saleCostRestater.restate(
            RestatableConsumers.salesOf(consumerCostChanges)
                .map { SaleLineCostChange(it.detailReference!!, it.oldCost, it.newCost) }
                .filter { it.oldCost.compareTo(it.newCost) != 0 }
        )
        saleCostRestatementHandlerForKafka.publish(stockRevision, consumerCostChanges)
        stockAdjustmentCostRestater.restate(
            RestatableConsumers.stockAdjustmentsOf(consumerCostChanges)
                .groupBy { it.documentReference }
                .map { (adjustmentReferenceNumber, costChanges) ->
                    StockAdjustmentCostChange(
                        adjustmentReferenceNumber, costChanges.sumOf { it.oldCost }, costChanges.sumOf { it.newCost }
                    )
                }
                .filter { it.oldCost.compareTo(it.newCost) != 0 }
        )
        stockAdjustmentRestatementHandlerForKafka.publish(stockRevision, consumerCostChanges)
    }
}
