package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionPreviewLedgerEntryFactory.entryOf
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.AdjustmentCostChange
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionLedgerEntries
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionPreviewLedgerEntryDto
import app.myliberty.easy_records.util.business.DisplayFormatters

// Builds the entries with the same functions the ledger processors post with.
object ConsumerRestatementLedgerPreviewWriter {

    fun write(
        consumerReplayPlans: List<ConsumerReplayPlan>,
        adjustmentCostChanges: Collection<AdjustmentCostChange>,
        revisedSourceText: String
    ): List<RevisionPreviewLedgerEntryDto> {
        val consumerCostChanges = ConsumerCostChange.ofPlans(consumerReplayPlans)
        return listOfNotNull(
            saleCogsRestatementEntry(consumerCostChanges, revisedSourceText),
            stockAdjustmentRestatementEntry(consumerCostChanges, adjustmentCostChanges, revisedSourceText),
        )
    }

    private fun saleCogsRestatementEntry(
        consumerCostChanges: List<ConsumerCostChange>,
        revisedSourceText: String
    ): RevisionPreviewLedgerEntryDto? {
        val saleCostChanges = RestatableConsumers.salesOf(consumerCostChanges)
        val oldCostTotal = saleCostChanges.sumOf { it.oldCost }
        val newCostTotal = saleCostChanges.sumOf { it.newCost }
        val oldCostText = DisplayFormatters.formatCurrency(oldCostTotal)
        val newCostText = DisplayFormatters.formatCurrency(newCostTotal)
        return entryOf(
            source = "Sale cost restatement",
            description = "Cost of goods sold for the sales that took stock from $revisedSourceText goes from " +
                "$oldCostText to $newCostText.",
            ledgerEntryRequests = RevisionLedgerEntries.saleCogsRestatement(oldCostTotal, newCostTotal)
        )
    }

    private fun stockAdjustmentRestatementEntry(
        consumerCostChanges: List<ConsumerCostChange>,
        adjustmentCostChanges: Collection<AdjustmentCostChange>,
        revisedSourceText: String
    ): RevisionPreviewLedgerEntryDto? {
        val adjustmentConsumerCostChanges = RestatableConsumers.stockAdjustmentsOf(consumerCostChanges)
        val oldCostTotal = adjustmentConsumerCostChanges.sumOf { it.oldCost }
        val newCostTotal = adjustmentConsumerCostChanges.sumOf { it.newCost }
        val oldCostText = DisplayFormatters.formatCurrency(oldCostTotal)
        val newCostText = DisplayFormatters.formatCurrency(newCostTotal)
        return entryOf(
            source = "Stock adjustment restatement",
            description = "The cost of the stock adjustments that took stock from $revisedSourceText goes from " +
                "$oldCostText to $newCostText.",
            ledgerEntryRequests = RevisionLedgerEntries.stockAdjustmentRestatement(adjustmentCostChanges.toList())
        )
    }
}
