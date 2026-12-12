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
) {

  fun finalize(updated: PurchaseSession): PurchaseSessionResponseDto {
    val touched = updated.markTouched(SessionContextProvider.getUserId())
    purchaseSessionStore.save(touched)
    return purchaseSessionAssembler.buildResponse(touched)
  }

  fun finalizeReportingRefusals(
    updated: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto>,
  ): PurchaseSessionResponseDto {
    val touched = updated.markTouched(SessionContextProvider.getUserId())
    purchaseSessionStore.save(touched)
    return purchaseSessionAssembler.buildResponse(touched, refusedBarcodes)
  }
}
