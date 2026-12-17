package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Component

@Component
class PurchaseSessionUpdateFinalizer(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionAssembler: PurchaseSessionAssembler,
  private val purchaseSessionValidator: PurchaseSessionValidator,
) {

  fun finalize(updated: PurchaseSession): PurchaseSessionResponseDto =
    finalize(updated, emptyList())

  fun finalizeReportingRefusals(
    updated: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
  ): PurchaseSessionResponseDto = finalize(updated, refusedBarcodes)

  private fun finalize(
    updated: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
  ): PurchaseSessionResponseDto {
    // Validate before touching the session so a refused mutation leaves both the
    // stored session and its timestamps untouched.
    purchaseSessionValidator.validate(updated)
    val touched = updated.markTouched(SessionContextProvider.getUserId())
    purchaseSessionStore.save(touched)
    return purchaseSessionAssembler.buildResponse(touched, refusedBarcodes)
  }
}
