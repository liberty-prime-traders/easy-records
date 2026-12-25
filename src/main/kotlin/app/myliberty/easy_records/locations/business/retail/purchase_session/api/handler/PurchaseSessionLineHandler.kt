package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionBarcodeLineFolder
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionLineHandler(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionUpdateFinalizer: PurchaseSessionUpdateFinalizer,
  private val purchaseSessionLineChangeApplier: PurchaseSessionLineChangeApplier,
  private val purchaseSessionBarcodeLineFolder: PurchaseSessionBarcodeLineFolder,
  private val purchaseSessionLock: PurchaseSessionLock,
  private val moduleGuard: ModuleGuard,
) {

  fun applyLineChanges(
    sessionId: UUID,
    purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
  ): PurchaseSessionResponseDto = purchaseSessionLock.withLock(sessionId) {
    val session = purchaseSessionStore.load(sessionId)
    purchaseSessionValidator.guardLocation(session)
    purchaseSessionValidator.guardMutable(session)
    val lineChanges = withoutUpdatesToRemovedLines(purchaseSessionLineRequestDto)
    val lineChangesHaveBarcodes = lineChanges.barcodesToAddOrIncrement.isNotEmpty()
    if (lineChangesHaveBarcodes) {
      moduleGuard.requireGranted(Module.BARCODE_SCANNING)
    }
    val scanBatchId = lineChanges.scanBatchId
    val replaysProcessedScanBatch = scanBatchId != null && scanBatchId == session.lastProcessedScanBatchId
    if (replaysProcessedScanBatch) {
      return@withLock purchaseSessionUpdateFinalizer.finalizeReportingRefusals(session, emptyList())
    }
    val foldedScans = purchaseSessionBarcodeLineFolder.fold(session, lineChanges)
    val effectiveLineChanges = foldedScans.purchaseSessionLineRequestDto
    val refusedBarcodes = foldedScans.refusedBarcodes
    val sessionWithScanBatch = session.copy(
      lastProcessedScanBatchId = scanBatchId ?: session.lastProcessedScanBatchId
    )
    val hasNoAdditions = effectiveLineChanges.additions.isEmpty()
    val hasNoUpdates = effectiveLineChanges.updates.isEmpty()
    val hasNoRemovals = effectiveLineChanges.removals.isEmpty()
    val carriesNoLineChange = hasNoAdditions && hasNoUpdates && hasNoRemovals
    if (lineChangesHaveBarcodes && carriesNoLineChange) {
      return@withLock purchaseSessionUpdateFinalizer.finalizeReportingRefusals(
        sessionWithScanBatch,
        refusedBarcodes,
      )
    }

    val linesByKey = session.lines.associateBy { it.identity.key() }
    purchaseSessionValidator.guardUpdatesTargetExistingLines(effectiveLineChanges.updates, linesByKey)
    val sessionWithEditedLines = purchaseSessionLineChangeApplier.applyAdditionsAndUpdates(
      session = session,
      purchaseSessionLineRequestDto = effectiveLineChanges,
      linesByKey = linesByKey,
    )
    val sessionWithoutRemovedLines = purchaseSessionLineChangeApplier.removeLines(
      sessionWithEditedLines,
      effectiveLineChanges.removals,
    )
    val updatedSession = sessionWithoutRemovedLines.copy(
      lastProcessedScanBatchId = sessionWithScanBatch.lastProcessedScanBatchId
    )
    val lineActivities = buildList {
      if (effectiveLineChanges.additions.isNotEmpty()) {
        add(
          PurchaseSessionActivity(
            PurchaseActivityAction.LINE_ADDED,
            mapOf("count" to effectiveLineChanges.additions.size),
          )
        )
      }
      if (effectiveLineChanges.updates.isNotEmpty()) {
        add(
          PurchaseSessionActivity(
            PurchaseActivityAction.LINE_UPDATED,
            mapOf("count" to effectiveLineChanges.updates.size),
          )
        )
      }
      if (effectiveLineChanges.removals.isNotEmpty()) {
        add(
          PurchaseSessionActivity(
            PurchaseActivityAction.LINE_REMOVED,
            mapOf("count" to effectiveLineChanges.removals.size),
          )
        )
      }
    }
    purchaseSessionUpdateFinalizer.finalizeReportingRefusals(
      updatedSession,
      refusedBarcodes,
      lineActivities,
    )
  }

  // A line edited and then removed before the changes were confirmed is only removed.
  private fun withoutUpdatesToRemovedLines(
    purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
  ): PurchaseSessionLineRequestDto {
    val removedLineKeys = purchaseSessionLineRequestDto.removals.map { it.key() }.toSet()
    return purchaseSessionLineRequestDto.copy(
      updates = purchaseSessionLineRequestDto.updates.filterNot { it.identity.key() in removedLineKeys }
    )
  }
}
