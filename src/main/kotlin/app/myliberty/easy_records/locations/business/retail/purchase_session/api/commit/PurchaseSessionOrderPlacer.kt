package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionAssembler
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionPersister
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionSaveResultApplier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionOrderPlacer(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionPersister: PurchaseSessionPersister,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionLock: PurchaseSessionLock,
) {

  fun placeOrder(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(session)
      purchaseSessionValidator.guardMutable(session)
      purchaseSessionValidator.guardNoDuplicateProducts(session.lines)
      purchaseSessionValidator.guardHasLines(session.lines)
      purchaseSessionValidator.guardPositiveUnitCosts(session.lines)
      val orderedPurchase = purchaseSessionPersister.placeOrder(session)
      val orderedSession = PurchaseSessionSaveResultApplier.apply(session, orderedPurchase)
        .markTouched(SessionContextProvider.getUserId())
      purchaseSessionStore.delete(sessionId)
      purchaseSessionAssembler.buildResponse(orderedSession)
    }
}
