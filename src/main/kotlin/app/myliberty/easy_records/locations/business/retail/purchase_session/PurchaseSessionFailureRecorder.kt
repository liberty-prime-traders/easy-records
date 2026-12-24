package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionFailureRecorder(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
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
      val sessionWithRef = session.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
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
}
