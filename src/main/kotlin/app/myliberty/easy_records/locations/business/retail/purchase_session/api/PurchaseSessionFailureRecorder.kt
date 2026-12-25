package app.myliberty.easy_records.locations.business.retail.purchase_session.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.activityContext
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionFailureRecorder(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
  private val purchaseSessionLock: PurchaseSessionLock,
) {

  private val log = LoggerFactory.getLogger(javaClass)

  fun record(
    sessionId: UUID,
    defaultAction: PurchaseActivityAction,
    failureCode: PurchaseFailureCode,
    failureMessage: String,
  ) {
    try {
      val session = purchaseSessionStore.loadOrNull(sessionId) ?: return
      val belongsToCurrentLocation = session.locationId == SessionContextProvider.getLocationId()
      if (!belongsToCurrentLocation) return
      val sessionWithRef = if (session.sessionRef != null) {
        session
      } else {
        persistSessionRef(sessionId) ?: return
      }
      purchaseActivityRecorder.recordFailed(
        context = sessionWithRef.activityContext(),
        action = defaultAction,
        failureCode = failureCode.code,
        failureMessage = failureMessage,
      )
    } catch (recordingException: Exception) {
      log.error("Could not record a failed purchase activity for session $sessionId", recordingException)
    }
  }

  private fun persistSessionRef(sessionId: UUID): PurchaseSession? =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.loadOrNull(sessionId) ?: return@withLock null
      val belongsToCurrentLocation = session.locationId == SessionContextProvider.getLocationId()
      if (!belongsToCurrentLocation) return@withLock null
      if (session.sessionRef != null) return@withLock session
      val sessionWithRef = session.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
      try {
        purchaseSessionStore.save(sessionWithRef)
      } catch (saveException: Exception) {
        log.warn("Could not keep the allocated activity reference for purchase session $sessionId", saveException)
      }
      sessionWithRef
    }

  fun recordUnreadableRequest(
    sessionId: UUID,
    defaultAction: PurchaseActivityAction,
    unreadableRequest: Throwable,
  ) {
    val causeChain = generateSequence(unreadableRequest) { it.cause }.toList()
    val purchaseFailure = causeChain.filterIsInstance<PurchaseFailure>().firstOrNull()
    if (purchaseFailure != null) {
      record(sessionId, defaultAction, purchaseFailure.code, purchaseFailure.message)
      return
    }
    val businessError = causeChain.filterIsInstance<LibertyGenericException>().firstOrNull()
    record(
      sessionId,
      defaultAction,
      PurchaseFailureCode.Request.INVALID_BODY,
      businessError?.message ?: UNREADABLE_BODY_MESSAGE,
    )
  }

  private companion object {
    const val UNREADABLE_BODY_MESSAGE = "The purchase details could not be read. Refresh the page and try again."
  }
}
