package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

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
) {

  fun applyLineChanges(
    sessionId: UUID,
    requestedLineChanges: PurchaseSessionLineRequestDto,
  ): PurchaseSessionResponseDto = purchaseSessionLock.withLock(sessionId) {
    val session = purchaseSessionStore.load(sessionId)
    purchaseSessionValidator.guardLocation(session)
    purchaseSessionValidator.guardMutable(session)
    val lineChanges = withoutUpdatesToRemovedLines(requestedLineChanges)
    val foldedScans = purchaseSessionBarcodeLineFolder.fold(session, lineChanges)
    val replaysProcessedScanBatch =
      lineChanges.scanBatchId != null && lineChanges.scanBatchId == session.lastProcessedScanBatchId
    val effectiveLineChanges = if (replaysProcessedScanBatch) {
      lineChanges.copy(barcodesToAddOrIncrement = emptyList())
    } else {
      foldedScans.lineRequestDto
    }
    val sessionWithScanBatch = session.copy(
      lastProcessedScanBatchId = lineChanges.scanBatchId ?: session.lastProcessedScanBatchId
    )
    val carriesNoLineChange = effectiveLineChanges.additions.isEmpty() &&
      effectiveLineChanges.updates.isEmpty() &&
      effectiveLineChanges.removals.isEmpty()
    if (lineChanges.barcodesToAddOrIncrement.isNotEmpty() && carriesNoLineChange) {
      return@withLock purchaseSessionUpdateFinalizer.finalizeReportingRefusals(
        sessionWithScanBatch,
        foldedScans.refusedBarcodes,
      )
    }

    val linesByKey = session.lines.associateBy { it.identity.key() }
    purchaseSessionValidator.guardUpdatesTargetExistingLines(effectiveLineChanges.updates, linesByKey)
    purchaseSessionValidator.guardNoDuplicateProductsAfterAdditions(
      session = session,
      additions = effectiveLineChanges.additions,
      removals = effectiveLineChanges.removals,
    )
    val sessionWithEditedLines = purchaseSessionLineChangeApplier.applyAdditionsAndUpdates(
      session = session,
      lineRequestDto = effectiveLineChanges,
      linesByKey = linesByKey,
    )
    val sessionWithoutRemovedLines = purchaseSessionLineChangeApplier.removeLines(
      sessionWithEditedLines,
      effectiveLineChanges.removals,
    )
    purchaseSessionValidator.guardNoDuplicateProducts(sessionWithoutRemovedLines.lines)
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
      foldedScans.refusedBarcodes,
      lineActivities,
    )
  }

  // A line edited and then removed before the changes were confirmed is only removed.
  private fun withoutUpdatesToRemovedLines(
    lineRequestDto: PurchaseSessionLineRequestDto,
  ): PurchaseSessionLineRequestDto {
    val removedLineKeys = lineRequestDto.removals.map { it.key() }.toSet()
    return lineRequestDto.copy(
      updates = lineRequestDto.updates.filterNot { it.identity.key() in removedLineKeys }
    )
  }
}
