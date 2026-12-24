package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityContext
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession

data class PurchaseSessionActivity(
  val action: PurchaseActivityAction,
  val details: Map<String, Any?>? = null,
)

fun PurchaseSession.activityContext(): PurchaseActivityContext {
  val currentSessionRef = sessionRef
    ?: throw IllegalStateException("Purchase session $sessionId has no sessionRef")
  return PurchaseActivityContext(
    sessionId = sessionId,
    sessionRef = currentSessionRef,
    purchaseId = purchaseId,
  )
}
