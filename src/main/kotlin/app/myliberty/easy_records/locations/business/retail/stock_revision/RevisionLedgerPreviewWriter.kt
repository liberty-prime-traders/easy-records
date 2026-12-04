package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.delivery.api.PurchaseDeliveryDataFetcher
import app.myliberty.easy_records.locations.business.retail.delivery.api.ValidatedDeliveryLineRevisionDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionPreviewLedgerEntryFactory.entryOf
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.AdjustmentCostChange
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionLedgerEntries
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionPreviewLedgerEntryDto
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.business.DisplayFormatters
import app.myliberty.easy_records.util.business.mappers.NameResolution
import org.springframework.stereotype.Component

@Component
@TransactionalOnLocationSchema(readOnly = true)
class RevisionLedgerPreviewWriter(
    private val purchaseDeliveryDataFetcher: PurchaseDeliveryDataFetcher,
    private val purchaseDataFetcher: PurchaseDataFetcher,
    private val nameResolution: NameResolution
) {

    fun write(
        validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto,
        consumerReplayPlans: List<ConsumerReplayPlan>,
        adjustmentCostChanges: Collection<AdjustmentCostChange>
    ): List<RevisionPreviewLedgerEntryDto> {
        return listOfNotNull(purchaseDeliveryRevisionEntry(validatedDeliveryLineRevision)) +
            ConsumerRestatementLedgerPreviewWriter.write(
                consumerReplayPlans, adjustmentCostChanges, "this delivery"
            )
    }

    private fun purchaseDeliveryRevisionEntry(
        validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto
    ): RevisionPreviewLedgerEntryDto? {
        val revisedLineTotal = Decimals.MoneyScale.multiply(
            validatedDeliveryLineRevision.revisedUserProvidedQuantityDelivered,
            validatedDeliveryLineRevision.revisedUnitCost
        )
        val replacementLineTotal = Decimals.MoneyScale.multiply(
            validatedDeliveryLineRevision.userProvidedQuantityDelivered,
            validatedDeliveryLineRevision.unitCost
        )
        if (revisedLineTotal.compareTo(replacementLineTotal) == 0) return null
        val supplierName = supplierNameOf(validatedDeliveryLineRevision)
        val direction = if (replacementLineTotal > revisedLineTotal) "rises" else "drops"
        val revisedLineTotalText = DisplayFormatters.formatCurrency(revisedLineTotal)
        val replacementLineTotalText = DisplayFormatters.formatCurrency(replacementLineTotal)
        return entryOf(
            source = "Purchase delivery revision",
            description = "This delivery line used to be worth $revisedLineTotalText. " +
                "It is now worth $replacementLineTotalText. " +
                "The amount we owe $supplierName $direction by the same amount.",
            ledgerEntryRequests = RevisionLedgerEntries.purchaseDeliveryRevision(
                revisedLineTotal, replacementLineTotal
            )
        )
    }

    private fun supplierNameOf(validatedDeliveryLineRevision: ValidatedDeliveryLineRevisionDto): String {
        val purchaseId = purchaseDeliveryDataFetcher
            .getOwners(validatedDeliveryLineRevision.revisedDeliveryLineId).purchaseId
        val supplierId = purchaseDataFetcher.findPurchaseInfoById(purchaseId).supplierId
        return nameResolution.organizationContacts(listOf(supplierId)).getValue(supplierId)
    }
}
