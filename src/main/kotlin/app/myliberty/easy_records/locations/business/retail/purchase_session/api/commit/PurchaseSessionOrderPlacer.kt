package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseDraftDriftGuard
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionAssembler
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionSaveResultApplier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionOrderPlacer(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionCommitter: PurchaseSessionCommitter,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionLock: PurchaseSessionLock,
  private val purchaseDraftDriftGuard: PurchaseDraftDriftGuard,
  private val purchaseSessionDraftRecovery: PurchaseSessionDraftRecovery,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  fun placeOrder(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val storedSession = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(storedSession)
      purchaseSessionDraftRecovery.guardNotAlreadyOrdered(storedSession)
      val recoveredSession = purchaseSessionDraftRecovery.recoverIfAlreadySaved(storedSession)
      val sessionWithRef = if (recoveredSession.sessionRef != null) {
        recoveredSession
      } else {
        recoveredSession.copy(sessionRef = purchaseActivityRecorder.allocateSessionRef())
      }
      val validatedSession = purchaseSessionValidator.validatedForSave(sessionWithRef)
      purchaseSessionValidator.guardHasLines(validatedSession.lines)
      purchaseSessionValidator.guardPositiveUnitCosts(validatedSession.lines)
      purchaseDraftDriftGuard.guardUnchanged(validatedSession)
      val orderedPurchase = purchaseSessionCommitter.placeOrder(validatedSession)
      val orderedSession = PurchaseSessionSaveResultApplier.apply(validatedSession, orderedPurchase)
        .markTouched(SessionContextProvider.getUserId())
      val response = purchaseSessionAssembler.buildResponse(orderedSession)
      purchaseSessionStore.delete(sessionId)
      response
    }
}
