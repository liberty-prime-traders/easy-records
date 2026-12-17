package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Component

@Component
class PurchaseSessionUpdateFinalizer(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseActivityRecorder: PurchaseActivityRecorder,
) {

  fun finalize(updated: PurchaseSession): PurchaseSessionResponseDto =
    finalize(updated, emptyList(), emptyList())

  fun finalize(
    updated: PurchaseSession,
    activity: PurchaseSessionActivity,
  ): PurchaseSessionResponseDto =
    finalize(updated, emptyList(), listOf(activity))

  fun finalizeReportingRefusals(
    updated: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
    activities: List<PurchaseSessionActivity> = emptyList(),
  ): PurchaseSessionResponseDto = finalize(updated, refusedBarcodes, activities)

  private fun finalize(
    updated: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
    activities: List<PurchaseSessionActivity>,
  ): PurchaseSessionResponseDto {
    // Validate before touching the session so a refused mutation leaves both the
    // stored session and its timestamps untouched.
    purchaseSessionValidator.validate(updated)
    val sessionWithRef = if (updated.sessionRef != null) {
      updated
    } else {
      updated.copy(sessionRef = purchaseActivityRecorder.allocateSessionRef())
    }
    val touched = sessionWithRef.markTouched(SessionContextProvider.getUserId())
    if (activities.isNotEmpty()) {
      val context = touched.activityContext()
      activities.forEach { activity ->
        purchaseActivityRecorder.recordSucceeded(context, activity.action, activity.details)
      }
    }
    purchaseSessionStore.save(touched)
    return purchaseSessionAssembler.buildResponse(touched, refusedBarcodes)
  }
}
