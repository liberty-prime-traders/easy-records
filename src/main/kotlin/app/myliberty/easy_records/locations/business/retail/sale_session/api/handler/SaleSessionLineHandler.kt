package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.FoldedScans
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBarcodeLineFolder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionRowIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationRemovedLines
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class SaleSessionLineHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val saleSessionStockOverlay: SaleSessionStockOverlay,
    private val saleSessionLineChangeApplier: SaleSessionLineChangeApplier,
    private val saleSessionLineActivityRecorder: SaleSessionLineActivityRecorder,
    private val saleSessionBarcodeLineFolder: SaleSessionBarcodeLineFolder,
) {

    @TransactionalOnLocationSchema
    fun applyLineChanges(sessionId: UUID, requestedLineChanges: SaleSessionLineRequestDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.EDIT_LINES)
        val lineChanges = withoutUpdatesToRemovedLines(requestedLineChanges)
        val foldedScans = saleSessionBarcodeLineFolder.fold(saleSession, lineChanges)
        val replaysProcessedScanBatch =
            lineChanges.scanBatchId != null && lineChanges.scanBatchId == saleSession.lastProcessedScanBatchId
        val lineRequestDto = if (replaysProcessedScanBatch) {
            lineChanges.copy(barcodesToAddOrIncrement = emptyList())
        } else {
            foldedScans.lineRequestDto
        }
        val sessionWithScanBatch =
            saleSession.copy(lastProcessedScanBatchId = lineChanges.scanBatchId ?: saleSession.lastProcessedScanBatchId)
        if (lineChanges.barcodesToAddOrIncrement.isNotEmpty() && lineRequestDto.carriesNoLineChange()) {
            return finalizeRecordingRefusals(saleSession, sessionWithScanBatch, foldedScans, replaysProcessedScanBatch)
        }
        if (lineRequestDto.additions.isNotEmpty()) {
            failingAs(SaleActivityAction.LINE_ADDED) {
                saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.ADD_LINE)
            }
        }

        val saleSessionLinesByKey = saleSession.saleLines.associateBy { it.identity.key() }
        failingAs(SaleActivityAction.LINE_QUANTITY_CHANGED) {
            guardUpdatesTargetExistingLines(lineRequestDto.updates, saleSessionLinesByKey)
        }

        val sessionWithEditedLines = if (lineRequestDto.additions.isEmpty() && lineRequestDto.updates.isEmpty()) {
            saleSession
        } else {
            failingAs(actionOfAdditionsAndUpdates(lineRequestDto)) {
                saleSessionLineChangeApplier.applyAdditionsAndUpdates(
                    saleSession, lineRequestDto, saleSessionLinesByKey
                )
            }
        }
        val sessionWithoutRemovedLines = failingAs(SaleActivityAction.LINE_REMOVED) {
            saleSessionLineChangeApplier.removeLines(sessionWithEditedLines, lineRequestDto.removals)
        }
        val updatedSaleSession = sessionWithoutRemovedLines.copy(
            productsVersion = saleSession.productsVersion + 1,
            lastProcessedScanBatchId = sessionWithScanBatch.lastProcessedScanBatchId,
        )
        saleSessionLineActivityRecorder.recordLineChanges(saleSession, updatedSaleSession.saleLines)
        return finalizeRecordingRefusals(saleSession, updatedSaleSession, foldedScans, replaysProcessedScanBatch)
    }

    private fun finalizeRecordingRefusals(
        saleSession: SaleSession,
        sessionToSave: SaleSession,
        foldedScans: FoldedScans,
        replaysProcessedScanBatch: Boolean,
    ): SaleSessionResponseDto {
        val refusedBarcodes = foldedScans.refusedScans.map { refusedScan -> refusedScan.refusedBarcodeDto }
        val saleSessionResponseDto = saleSessionUpdateFinalizer.finalizeReportingRefusals(
            saleSessionStockOverlay.populate(sessionToSave), refusedBarcodes
        )
        if (!replaysProcessedScanBatch) {
            saleSessionLineActivityRecorder.recordRefusedScans(saleSession, foldedScans.refusedScans)
        }
        return saleSessionResponseDto
    }

    @TransactionalOnLocationSchema
    fun restoreLine(sessionId: UUID, rowIdentityDto: SaleSessionRowIdentityDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.RESTORE_REMOVED_LINE)
        val targetLineKey = rowIdentityDto.identity.key()
        val updatedSaleSession = PendingConsolidationRemovedLines.restore(saleSession, targetLineKey)
        val restoredLine = updatedSaleSession.saleLines.first { it.lineKey == targetLineKey }
        saleSessionLineActivityRecorder.recordLineRestored(saleSession, restoredLine)
        return saleSessionUpdateFinalizer.finalize(saleSessionStockOverlay.populate(updatedSaleSession))
    }

    // The route records one default action for a refused call; a failure that names no action takes the step's own.
    private fun <Result> failingAs(saleActivityAction: SaleActivityAction, step: () -> Result): Result {
        try {
            return step()
        } catch (saleFailure: SaleFailure) {
            throw saleFailure.withActionIfUnset(saleActivityAction)
        }
    }

    private fun actionOfAdditionsAndUpdates(lineRequestDto: SaleSessionLineRequestDto): SaleActivityAction {
        val onlyAdditions = lineRequestDto.updates.isEmpty()
        return if (onlyAdditions) SaleActivityAction.LINE_ADDED else SaleActivityAction.LINE_QUANTITY_CHANGED
    }

    private fun guardUpdatesTargetExistingLines(
        updates: List<SaleSessionLineUpdateDto>,
        saleSessionLinesByKey: Map<UUID, SaleSessionLine>,
    ) {
        updates.map { it.identity.key() }
            .filterNot { saleSessionLinesByKey.containsKey(it) }
            .let {
                if (it.isNotEmpty()) {
                    throw SaleFailure(
                        SaleFailureCode.Line.UPDATE_NOT_IN_SESSION,
                        "Attempted to update a line that is not in the session"
                    )
                }
            }
    }

    private fun SaleSessionLineRequestDto.carriesNoLineChange(): Boolean =
        additions.isEmpty() && updates.isEmpty() && removals.isEmpty()

    // A line edited and then removed before the changes were confirmed is only removed.
    private fun withoutUpdatesToRemovedLines(lineRequestDto: SaleSessionLineRequestDto): SaleSessionLineRequestDto {
        val removedLineKeys = lineRequestDto.removals.map { it.key() }.toSet()
        return lineRequestDto.copy(updates = lineRequestDto.updates.filterNot { it.identity.key() in removedLineKeys })
    }
}
