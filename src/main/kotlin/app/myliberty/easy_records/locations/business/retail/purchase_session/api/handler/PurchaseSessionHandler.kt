package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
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

  fun start(sessionStartDto: PurchaseSessionStartDto): PurchaseSessionResponseDto {
    sessionStartDto.copyFromPurchaseId?.let { sourcePurchaseId ->
      return purchaseSessionUpdateFinalizer.finalize(
        purchaseSessionCopier.copyFromPurchase(UUID.randomUUID(), sourcePurchaseId),
        PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_COPIED),
      )
    }
    val purchaseId = sessionStartDto.purchaseId
    if (purchaseId != null) {
      return purchaseSessionLock.withLock(purchaseId) {
        val existingSession = purchaseSessionStore.findOpenSessionForPurchase(purchaseId)
        if (existingSession != null) {
          // Passive short-circuit, like the sale session: don't bump lastAccessed so
          // the caller gets the active-user warning while another user is editing.
          purchaseSessionValidator.guardLocation(existingSession)
          return@withLock purchaseSessionAssembler.buildResponse(existingSession)
        }
        purchaseSessionUpdateFinalizer.finalize(
          purchaseSessionLoader.loadFromDraft(UUID.randomUUID(), purchaseId),
          PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_OPENED),
        )
      }
    }
    val supplierId = sessionStartDto.supplierId!!
    return purchaseSessionUpdateFinalizer.finalize(
      purchaseSessionLoader.newSession(UUID.randomUUID(), supplierId),
      PurchaseSessionActivity(PurchaseActivityAction.PURCHASE_STARTED),
    )
  }

  fun acquireSession(sessionId: UUID): PurchaseSessionResponseDto = visit(sessionId)

  fun getSessionsForUnsavedPurchases(mineOnly: Boolean): List<PurchaseSessionSummaryDto> {
    val userId = SessionContextProvider.getUserId()
    val locationId = SessionContextProvider.getLocationId()
    return purchaseSessionStore.listOpenSessions()
      .filter { session ->
        session.locationId == locationId &&
          session.purchaseId == null &&
          (!mineOnly || session.createdById == userId)
      }
      .let { sessions -> purchaseSessionAssembler.buildSummaries(sessions) }
  }

  fun abandon(sessionId: UUID) {
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.loadOrNull(sessionId) ?: return@withLock
      purchaseSessionValidator.guardLocation(session)
      val sessionWithRef = if (session.sessionRef != null) {
        session
      } else {
        session.copy(sessionRef = purchaseActivityRecorder.allocateSessionRef())
      }
      purchaseActivityRecorder.recordSucceeded(
        sessionWithRef.activityContext(),
        PurchaseActivityAction.SESSION_ABANDONED,
      )
      purchaseSessionStore.delete(sessionId)
    }
  }

  private fun visit(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(session)
      val sessionWithRef = if (session.sessionRef != null) {
        session
      } else {
        session.copy(sessionRef = purchaseActivityRecorder.allocateSessionRef())
      }
      val visitedSession = sessionWithRef.markVisited(SessionContextProvider.getUserId())
      purchaseActivityRecorder.recordSucceeded(
        visitedSession.activityContext(),
        PurchaseActivityAction.PURCHASE_OPENED,
      )
      purchaseSessionStore.save(visitedSession)
      purchaseSessionAssembler.buildResponse(visitedSession)
    }
}
