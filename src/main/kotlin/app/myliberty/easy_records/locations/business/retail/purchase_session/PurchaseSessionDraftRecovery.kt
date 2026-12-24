package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Component

@Component
class PurchaseSessionDraftRecovery(
  private val purchaseActivityLog: PurchaseActivityLog,
  private val purchaseSessionLoader: PurchaseSessionLoader,
) {

  fun recoverIfAlreadySaved(session: PurchaseSession): PurchaseSession {
    if (session.purchaseId != null) return session
    val savedPurchaseId = purchaseActivityLog.draftPurchaseIdOfSession(session.sessionId) ?: return session
    val loadedSession = purchaseSessionLoader.loadFromDraft(session.sessionId, savedPurchaseId)
    return loadedSession.copy(
      createdById = session.createdById,
      createdAt = session.createdAt,
      sessionRef = session.sessionRef,
    )
  }

  fun guardNotAlreadyOrdered(session: PurchaseSession) {
    val orderedPurchaseId = purchaseActivityLog.orderedPurchaseIdOfSession(session.sessionId)
    if (orderedPurchaseId == null) return
    throw PurchaseFailure(
      PurchaseFailureCode.Purchase.ALREADY_ORDERED,
      "This purchase was already ordered. Refresh the Purchases list to see it."
    )
  }
}
