package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityContext
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionFailureRecorder(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  private val log = LoggerFactory.getLogger(javaClass)

  fun record(sessionId: UUID, defaultAction: PurchaseActivityAction, failureMessage: String?) {
    try {
      val session = purchaseSessionStore.loadOrNull(sessionId) ?: return
      if (session.locationId != SessionContextProvider.getLocationId()) return
      val sessionRef = session.sessionRef ?: purchaseActivityRecorder.allocateSessionRef()
      purchaseActivityRecorder.recordFailed(
        context = PurchaseActivityContext(
          sessionId = session.sessionId,
          sessionRef = sessionRef,
          purchaseId = session.purchaseId,
        ),
        action = defaultAction,
        failureCode = UNEXPECTED_FAILURE_CODE,
        failureMessage = failureMessage ?: UNEXPECTED_FAILURE_CODE,
      )
    } catch (recordingException: Exception) {
      log.error("Could not record a failed purchase activity for session $sessionId", recordingException)
    }
  }

  private companion object {
    const val UNEXPECTED_FAILURE_CODE = "UNEXP"
  }
}
