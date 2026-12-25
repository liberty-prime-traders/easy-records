package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionAssembler
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionCopier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLoader
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.activityContext
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionStartDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionHandler(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionLoader: PurchaseSessionLoader,
  private val purchaseSessionCopier: PurchaseSessionCopier,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionUpdateFinalizer: PurchaseSessionUpdateFinalizer,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionLock: PurchaseSessionLock,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  fun start(purchaseSessionStartDto: PurchaseSessionStartDto): PurchaseSessionResponseDto {
    purchaseSessionStartDto.copyFromPurchaseId?.let { sourcePurchaseId ->
      return purchaseSessionUpdateFinalizer.finalize(
        purchaseSessionCopier.copyFromPurchase(UUID.randomUUID(), sourcePurchaseId),
        PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_COPIED),
      )
    }
    val purchaseId = purchaseSessionStartDto.purchaseId
    if (purchaseId != null) {
      return purchaseSessionLock.withLock(purchaseId) {
        val existingSession = purchaseSessionStore.findOpenSessionForPurchase(purchaseId)
        if (existingSession != null) {
          // Passive short-circuit like the sale session: keep lastAccessed unchanged for the active-user warning.
          purchaseSessionValidator.guardLocation(existingSession)
          return@withLock purchaseSessionAssembler.buildResponse(existingSession)
        }
        purchaseSessionUpdateFinalizer.finalize(
          purchaseSessionLoader.loadFromDraft(UUID.randomUUID(), purchaseId),
          PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_OPENED),
        )
      }
    }
    val supplierId = purchaseSessionStartDto.supplierId
      ?: throw IllegalStateException("A purchase session start needs a supplier")
    return purchaseSessionUpdateFinalizer.finalize(
      purchaseSessionLoader.newSession(UUID.randomUUID(), supplierId),
      PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_STARTED),
    )
  }

  fun acquireSession(sessionId: UUID): PurchaseSessionResponseDto = visit(sessionId)

  fun getSessionsForUnsavedPurchases(mineOnly: Boolean): List<PurchaseSessionSummaryDto> {
    val userId = SessionContextProvider.getUserId()
    val locationId = SessionContextProvider.getLocationId()
    val openSessions = purchaseSessionStore.listOpenSessions(
      locationId = locationId,
      createdById = if (mineOnly) userId else null,
    )
    val unsavedSessions = openSessions.filter { it.purchaseId == null }.take(MAXIMUM_UNSAVED_PURCHASES)
    return purchaseSessionAssembler.buildSummaries(unsavedSessions)
  }

  fun abandon(sessionId: UUID) {
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.loadOrNull(sessionId) ?: return@withLock
      purchaseSessionValidator.guardLocation(session)
      val sessionWithRef = session.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
      try {
        purchaseSessionStore.delete(sessionId)
      } catch (exception: Exception) {
        throw PurchaseFailure(
          PurchaseFailureCode.Session.STORE_NOT_UPDATED,
          "The unsaved purchase could not be discarded. Try again.",
        )
      }
      purchaseActivityRecorder.recordSucceeded(
        sessionWithRef.activityContext(),
        PurchaseActivityAction.SESSION_ABANDONED,
      )
    }
  }

  private fun visit(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(session)
      val sessionWithRef = session.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
      val visitedSession = sessionWithRef.markVisited(SessionContextProvider.getUserId())
      purchaseSessionStore.save(visitedSession)
      purchaseActivityRecorder.recordSucceeded(
        visitedSession.activityContext(),
        PurchaseActivityAction.PURCHASE_OPENED,
      )
      purchaseSessionAssembler.buildResponse(visitedSession)
    }

  private companion object {
    const val MAXIMUM_UNSAVED_PURCHASES = 200
  }
}
