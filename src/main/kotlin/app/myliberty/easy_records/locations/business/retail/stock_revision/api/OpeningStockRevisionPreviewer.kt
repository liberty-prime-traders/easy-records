package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock_revision.AdjustmentCostChangeResolver
import app.myliberty.easy_records.locations.business.retail.stock_revision.ConsumerCostChange
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessor
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionLedgerPreviewWriter
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionGuidanceWriter
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionPreviewStoryWriter
import app.myliberty.easy_records.locations.business.retail.stock_revision.RevisionSourceWording
import app.myliberty.easy_records.util.business.DisplayFormatters
import org.springframework.stereotype.Service

// Takes no lock, so a preview can differ from the save, which assesses again under the product lock.
@Service
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockRevisionPreviewer(
    private val openingStockRevisionAssessor: OpeningStockRevisionAssessor,
    private val adjustmentCostChangeResolver: AdjustmentCostChangeResolver,
) {

    fun preview(openingStockRevisionRequest: OpeningStockRevisionRequest): OpeningStockRevisionPreviewDto {
        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)
        val validatedOpeningStockRevision = assessment.validatedOpeningStockRevision
        val layerRevisionAssessment = assessment.layerRevisionAssessment
        if (validatedOpeningStockRevision == null || layerRevisionAssessment == null) {
            return OpeningStockRevisionPreviewDto(
                openingStockId = openingStockRevisionRequest.openingStockId,
                changeSummary = "",
                transactions = assessment.rejectionProblems.map(RevisionPreviewStoryWriter::blockingItem),
                guidance = emptyList(),
                ledgerEntries = emptyList(),
            )
        }
        val consumerReplayPlans = layerRevisionAssessment.replayResult.consumerReplayPlans
        val adjustmentCostChangeByReference =
            adjustmentCostChangeResolver.byAdjustmentReference(ConsumerCostChange.ofPlans(consumerReplayPlans))
        val ledgerEntries = if (assessment.blockingProblems.isEmpty()) {
            OpeningStockRevisionLedgerPreviewWriter.write(
                validatedOpeningStockRevision, consumerReplayPlans, adjustmentCostChangeByReference.values
            )
        } else {
            emptyList()
        }
        val quantityBreakdown = layerRevisionAssessment.quantityBreakdown
        val before = "${quantityBreakdown.renderUserProvided(
            validatedOpeningStockRevision.previousUserProvidedQuantity, validatedOpeningStockRevision.previousUnitId
        )} at ${DisplayFormatters.formatCurrency(validatedOpeningStockRevision.previousUnitCost)}"
        val after = "${quantityBreakdown.renderUserProvided(
            validatedOpeningStockRevision.replacementUserProvidedQuantity, validatedOpeningStockRevision.replacementUnitId
        )} at ${DisplayFormatters.formatCurrency(validatedOpeningStockRevision.replacementUnitCost)}"
        return OpeningStockRevisionPreviewDto(
            openingStockId = validatedOpeningStockRevision.openingStockId,
            changeSummary = "$before becomes $after.",
            transactions = RevisionPreviewStoryWriter.write(
                layerRevisionAssessment.replayResult,
                layerRevisionAssessment.reservationProblems,
                quantityBreakdown,
                layerRevisionAssessment.replacementStockEntryId,
                adjustmentCostChangeByReference,
                RevisionSourceWording.OPENING_STOCK,
            ),
            guidance = RevisionGuidanceWriter.write(layerRevisionAssessment, RevisionSourceWording.OPENING_STOCK),
            ledgerEntries = ledgerEntries,
        )
    }
}
