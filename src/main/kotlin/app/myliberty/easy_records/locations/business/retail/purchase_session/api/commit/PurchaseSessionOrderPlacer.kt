package app.myliberty.easy_records.locations.business.retail.purchase_session.api.commit

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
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
  private val purchaseSessionDraftRecovery: PurchaseSessionDraftRecovery,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  fun placeOrder(sessionId: UUID): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val storedSession = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(storedSession)
      purchaseSessionDraftRecovery.guardNotAlreadyOrdered(storedSession)
      val recoveredSession = purchaseSessionDraftRecovery.recoverIfAlreadySaved(storedSession)
      val sessionWithRef = recoveredSession.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
      purchaseSessionValidator.guardCanPlaceOrder(sessionWithRef)
      val orderedPurchase = purchaseSessionCommitter.placeOrder(sessionWithRef)
      val orderedSession = PurchaseSessionSaveResultApplier.apply(sessionWithRef, orderedPurchase)
        .markTouched(SessionContextProvider.getUserId())
      val response = purchaseSessionAssembler.buildResponse(orderedSession)
      try {
        purchaseSessionStore.delete(sessionId)
      } catch (exception: Exception) {
        throw PurchaseFailure(
          PurchaseFailureCode.Session.STORE_NOT_UPDATED,
          "The purchase was ordered, but it could not be removed from your unsaved purchases. " +
            "Refresh the Purchases list.",
        )
      }
      response
    }
}
