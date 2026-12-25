package app.myliberty.easy_records.locations.business.retail.purchase_session.api

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityEntry
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionActivityReader(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseActivityLog: PurchaseActivityLog,
) {

  fun activityFor(
    sessionId: UUID,
    limit: Int = PurchaseActivityLog.DEFAULT_LIMIT,
  ): List<PurchaseActivityEntry> {
    val session = purchaseSessionStore.loadOrNull(sessionId)
    if (session != null) {
      purchaseSessionValidator.guardLocation(session)
      return purchaseActivityLog.entriesFor(sessionId, session.purchaseId, limit)
    }
    val entries = purchaseActivityLog.entriesFor(sessionId, null, limit)
    if (entries.isEmpty()) {
      throw PurchaseFailure(
        PurchaseFailureCode.Session.NOT_FOUND,
        "This unsaved purchase expired or was already completed. Start a new one.",
      )
    }
    return entries
  }
}
