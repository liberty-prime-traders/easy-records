package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionPersister
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionSaveResultApplier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionDraftSaver(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionPersister: PurchaseSessionPersister,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionUpdateFinalizer: PurchaseSessionUpdateFinalizer,
  private val purchaseSessionLock: PurchaseSessionLock,
) {

  fun saveDraft(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(session)
      purchaseSessionValidator.guardMutable(session)
      val savedPurchase = purchaseSessionPersister.saveDraft(session)
      purchaseSessionUpdateFinalizer.finalize(
        PurchaseSessionSaveResultApplier.apply(session, savedPurchase)
      )
    }
}
