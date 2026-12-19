package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component

/**
 * Refuses to save a linked session when the draft changed outside it (for example
 * through the legacy purchase endpoints) since the session loaded or last saved it.
 * Sessions without a signature (a new session or one stored before signatures)
 * are left to PurchaseService's own DRAFT check.
 */
@Component
class PurchaseDraftDriftGuard(
  private val purchaseDraftSnapshotFetcher: PurchaseDraftSnapshotFetcher,
) {

  fun guardUnchanged(session: PurchaseSession) {
    val purchaseId = session.purchaseId ?: return
    val baseline = session.purchaseSignature ?: return
    val current = PurchaseDraftSignature.of(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId))
    if (current != baseline) {
      val purchaseLabel = session.referenceNumber ?: purchaseId.toString()
      throw LibertyGenericException(
        "Purchase $purchaseLabel was changed outside this session. " +
          "Refresh the page and reopen the purchase before saving."
      )
    }
  }
}
