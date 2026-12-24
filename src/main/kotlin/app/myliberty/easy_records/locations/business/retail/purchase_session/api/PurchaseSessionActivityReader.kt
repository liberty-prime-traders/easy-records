package app.myliberty.easy_records.locations.business.retail.purchase_session.api

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityEntry
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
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
    val session = purchaseSessionStore.load(sessionId)
    purchaseSessionValidator.guardLocation(session)
    return purchaseActivityLog.entriesFor(sessionId, session.purchaseId, limit)
  }
}
