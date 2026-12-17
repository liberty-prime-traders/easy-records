package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityContext
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionPersister
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Service

/**
 * Persists the draft or order and its activity row in one transaction, so a session
 * never observes a committed purchase without the recovery marker that points at it.
 */
@Service
class PurchaseSessionCommitter(
  private val purchaseSessionPersister: PurchaseSessionPersister,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  @TransactionalOnLocationSchema
  fun saveDraft(session: PurchaseSession): PurchaseResponseDto {
    val savedPurchase = purchaseSessionPersister.saveDraft(session)
    commitActivity(session, savedPurchase.id, PurchaseActivityAction.DRAFT_SAVED)
    return savedPurchase
  }

  @TransactionalOnLocationSchema
  fun placeOrder(session: PurchaseSession): PurchaseResponseDto {
    val orderedPurchase = purchaseSessionPersister.placeOrder(session)
    commitActivity(session, orderedPurchase.id, PurchaseActivityAction.PURCHASE_ORDERED)
    return orderedPurchase
  }

  private fun commitActivity(session: PurchaseSession, purchaseId: java.util.UUID, action: PurchaseActivityAction) {
    if (session.purchaseId == null) {
      purchaseActivityRecorder.attachPurchaseToSession(session.sessionId, purchaseId)
    }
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
