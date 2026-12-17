package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionUiOptions
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import java.util.UUID

object PurchaseSessionUiOptionsBuilder {

  fun build(
    session: PurchaseSession,
    inactiveLocationProductIds: Set<UUID>,
    showActiveUserWarning: Boolean,
  ): PurchaseSessionUiOptions {
    val mutable = session.originalPurchaseStatus == PurchaseStatus.DRAFT
    val inactiveProductBlockers = session.lines
      .filter { it.locationProductId in inactiveLocationProductIds }
      .map { "${it.productPrintLabel} is no longer active" }
      .distinct()
    return PurchaseSessionUiOptions(
      canAddLines = mutable,
      canEditLines = mutable,
      canChangeSupplier = mutable,
      canSaveDraft = mutable,
      canPlaceOrder = mutable,
      canCopyPurchase = session.purchaseId != null,
      saveDraftBlockers = if (mutable) inactiveProductBlockers else emptyList(),
      placeOrderBlockers = if (mutable) placeOrderBlockers(session) + inactiveProductBlockers else emptyList(),
      showActiveUserWarning = showActiveUserWarning,
    )
  }

  private fun placeOrderBlockers(session: PurchaseSession): List<String> = listOfNotNull(
    "Purchase must have at least one line".takeIf { session.lines.isEmpty() },
    "All line unit costs must be positive".takeIf { session.lines.any { it.unitCost.signum() <= 0 } },
  )
}
