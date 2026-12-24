package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityContext
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseDraftDriftGuard
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionPersister
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Service
import java.util.UUID

// Performs the drift check inside the purchase transaction so the row lock is already held.
@Service
class PurchaseSessionCommitter(
  private val purchaseSessionPersister: PurchaseSessionPersister,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
  private val purchaseDataFetcher: PurchaseDataFetcher,
  private val purchaseDraftDriftGuard: PurchaseDraftDriftGuard,
) {

  @TransactionalOnLocationSchema
  fun saveDraft(session: PurchaseSession): PurchaseResponseDto {
    guardLinkedDraftUnchanged(session)
    val savedPurchase = purchaseSessionPersister.saveDraft(session)
    commitActivity(session, savedPurchase.id, PurchaseActivityAction.DRAFT_SAVED)
    return savedPurchase
  }

  @TransactionalOnLocationSchema
  fun placeOrder(session: PurchaseSession): PurchaseResponseDto {
    guardLinkedDraftUnchanged(session)
    val orderedPurchase = purchaseSessionPersister.placeOrder(session)
    commitActivity(session, orderedPurchase.id, PurchaseActivityAction.PURCHASE_ORDERED)
    return orderedPurchase
  }

  private fun guardLinkedDraftUnchanged(session: PurchaseSession) {
    val purchaseId = session.purchaseId ?: return
    purchaseDataFetcher.lockAndGetPurchase(purchaseId)
    purchaseDraftDriftGuard.guardUnchanged(session)
  }

  private fun commitActivity(session: PurchaseSession, purchaseId: UUID, action: PurchaseActivityAction) {
    val sessionRef = session.sessionRef
      ?: throw IllegalStateException("Purchase session ${session.sessionId} has no sessionRef")
    purchaseActivityRecorder.recordSucceeded(
      context = PurchaseActivityContext(
        sessionId = session.sessionId,
        sessionRef = sessionRef,
        purchaseId = purchaseId,
      ),
      action = action,
    )
  }
}
