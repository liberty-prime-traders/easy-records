package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class PurchaseSessionUpdateFinalizer(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  fun finalize(session: PurchaseSession): PurchaseSessionResponseDto =
    finalize(session, emptyList(), emptyList(), persistedChanges = false)

  fun finalize(
    session: PurchaseSession,
    activity: PurchaseSessionActivity,
  ): PurchaseSessionResponseDto =
    finalize(session, emptyList(), listOf(activity), persistedChanges = false)

  fun finalizeReportingRefusals(
    session: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
    activities: List<PurchaseSessionActivity> = emptyList(),
  ): PurchaseSessionResponseDto = finalize(session, refusedBarcodes, activities, persistedChanges = false)

  fun finalizeAfterPersist(session: PurchaseSession): PurchaseSessionResponseDto =
    finalize(session, emptyList(), emptyList(), persistedChanges = true)

  private fun finalize(
    session: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
    activities: List<PurchaseSessionActivity>,
    persistedChanges: Boolean,
  ): PurchaseSessionResponseDto {
    purchaseSessionValidator.validate(session)
    val sessionWithRef = session.withSessionRef(purchaseActivityRecorder::allocateSessionRef)
    val savedSession = sessionWithRef.markTouched(SessionContextProvider.getUserId())
    if (activities.isNotEmpty()) {
      val context = savedSession.activityContext()
      activities.forEach { activity ->
        purchaseActivityRecorder.recordSucceeded(context, activity.action, activity.details)
      }
    }
    saveSession(savedSession, persistedChanges)
    return purchaseSessionAssembler.buildResponse(savedSession, refusedBarcodes)
  }

  private fun saveSession(session: PurchaseSession, persistedChanges: Boolean) {
    try {
      purchaseSessionStore.save(session)
    } catch (exception: Exception) {
      if (!persistedChanges) throw exception
      log.error("Could not update the unsaved purchase after saving the draft", exception)
      throw PurchaseFailure(
        PurchaseFailureCode.Session.STORE_NOT_UPDATED,
        "The draft was saved, but the unsaved purchase could not be updated. " +
          "Refresh the page and reopen the draft from the Purchases list."
      )
    }
  }

  private companion object {
    val log = LoggerFactory.getLogger(PurchaseSessionUpdateFinalizer::class.java)
  }
}
