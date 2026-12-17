package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component

/**
 * The session store is updated after the database commit, so a store failure can leave
 * a session that never learned its draft exists. Retrying would create a second draft;
 * this rebuilds the session from the draft the first save created instead.
 */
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
    if (session.purchaseId != null) return
    val orderedPurchaseId = purchaseActivityLog.orderedPurchaseIdOfSession(session.sessionId) ?: return
    throw LibertyGenericException(
      "Purchase order from this session was already placed ($orderedPurchaseId). " +
        "Refresh the purchases grid before trying again."
    )
  }
}
