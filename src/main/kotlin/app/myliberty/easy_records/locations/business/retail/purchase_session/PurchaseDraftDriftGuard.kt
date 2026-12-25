package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Component

@Component
class PurchaseDraftDriftGuard(
  private val purchaseDraftSnapshotFetcher: PurchaseDraftSnapshotFetcher,
) {

  fun guardUnchanged(session: PurchaseSession) {
    val purchaseId = session.purchaseId ?: return
    val baseline = session.purchaseSignature ?: return
    val current = PurchaseDraftSignature.of(purchaseDraftSnapshotFetcher.getDraftState(purchaseId))
    if (current == baseline) return
    val purchaseLabel = session.referenceNumber?.let { referenceNumber -> "Purchase $referenceNumber" }
      ?: "This purchase"
    throw PurchaseFailure(
      PurchaseFailureCode.Purchase.CHANGED_OUTSIDE,
      "$purchaseLabel was changed elsewhere. Refresh the page and reopen it from the Purchases list."
    )
  }
}
