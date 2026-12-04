package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionPreviewLedgerEntryFactory.entryOf
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.AdjustmentCostChange
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionLedgerEntries
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionPreviewLedgerEntryDto
import app.myliberty.easy_records.util.business.DisplayFormatters

object OpeningStockRevisionLedgerPreviewWriter {

    fun write(
        validatedOpeningStockRevision: ValidatedOpeningStockRevision,
        consumerReplayPlans: List<ConsumerReplayPlan>,
        adjustmentCostChanges: Collection<AdjustmentCostChange>
    ): List<RevisionPreviewLedgerEntryDto> =
        listOfNotNull(openingStockRevisionEntry(validatedOpeningStockRevision)) +
            ConsumerRestatementLedgerPreviewWriter.write(
                consumerReplayPlans, adjustmentCostChanges, RevisionSourceWording.OPENING_STOCK.thisSource
            )

    private fun openingStockRevisionEntry(
        validatedOpeningStockRevision: ValidatedOpeningStockRevision
    ): RevisionPreviewLedgerEntryDto? {
        val previousTotalCost = validatedOpeningStockRevision.previousTotalCost
        val replacementTotalCost = validatedOpeningStockRevision.replacementTotalCost
        if (previousTotalCost.compareTo(replacementTotalCost) == 0) return null
        val direction = if (replacementTotalCost > previousTotalCost) "rises" else "drops"
        return entryOf(
            source = "Opening stock revision",
            description = "This opening stock used to be worth ${DisplayFormatters.formatCurrency(previousTotalCost)}. " +
                "It is now worth ${DisplayFormatters.formatCurrency(replacementTotalCost)}. " +
                "The opening balance equity $direction by the same amount.",
            ledgerEntryRequests = RevisionLedgerEntries.openingStockRevision(previousTotalCost, replacementTotalCost)
        )
    }
}
