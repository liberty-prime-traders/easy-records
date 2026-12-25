package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionValidator(
  private val locationProductService: LocationProductService,
) {

  fun validate(session: PurchaseSession) {
    guardNoDuplicateProducts(session.lines)
    session.lines.forEach { line ->
      Decimals.requireWithinMaximum(
        line.lineTotal(),
        Decimals.MAXIMUM_TRANSACTION_AMOUNT,
        "Line total of ${line.productLabel}",
      )
    }
    Decimals.requireWithinMaximum(
      session.orderedTotal(),
      Decimals.MAXIMUM_TRANSACTION_AMOUNT,
      "Purchase total",
    )
  }

  fun guardMutable(session: PurchaseSession) {
    if (session.mutable()) return
    throw PurchaseFailure(
      PurchaseFailureCode.Session.NOT_MUTABLE,
      "This purchase can no longer be changed. Copy it from the Purchases list to start a new one."
    )
  }

  fun guardLocation(session: PurchaseSession) {
    if (session.locationId == SessionContextProvider.getLocationId()) return
    throw PurchaseFailure(
      PurchaseFailureCode.Session.LOCATION_MISMATCH,
      "This unsaved purchase belongs to another location. Open Purchases for that location."
    )
  }

  fun validatedForSave(session: PurchaseSession): PurchaseSession {
    guardMutable(session)
    validate(session)
    guardAllProductsActive(session)
    return session
  }

  fun guardCanPlaceOrder(session: PurchaseSession) {
    validatedForSave(session)
    guardHasLines(session.lines)
    guardPositiveUnitCosts(session.lines)
  }

  fun guardAllProductsActive(session: PurchaseSession) {
    try {
      locationProductService.guardAllActive(session.lines.map { it.locationProductId })
    } catch (refusal: LibertyGenericException) {
      throw PurchaseFailure(PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE, PRODUCT_UNAVAILABLE_MESSAGE)
    }
  }

  fun guardUpdatesTargetExistingLines(
    updates: List<PurchaseSessionLineUpdateDto>,
    linesByKey: Map<UUID, PurchaseSessionLine>,
  ) {
    val unknownUpdateKeys = updates.map { it.identity.key() }.filterNot { linesByKey.containsKey(it) }
    if (unknownUpdateKeys.isEmpty()) return
    throw PurchaseFailure(
      PurchaseFailureCode.Line.UPDATE_NOT_FOUND,
      "A line changed before the purchase was updated. Refresh the page and try again."
    )
  }

  fun guardNoDuplicateProducts(lines: List<PurchaseSessionLine>) {
    val productIds = lines.map { it.locationProductId }
    if (productIds.size == productIds.toSet().size) return
    throw PurchaseFailure(PurchaseFailureCode.Line.DUPLICATE_PRODUCT, DUPLICATE_PRODUCT_MESSAGE)
  }

  fun guardHasLines(lines: List<PurchaseSessionLine>) {
    if (lines.isNotEmpty()) return
    throw PurchaseFailure(PurchaseFailureCode.Line.NO_LINES, ADD_LINE_MESSAGE)
  }

  fun guardPositiveUnitCosts(lines: List<PurchaseSessionLine>) {
    if (lines.none { it.unitCost.signum() <= 0 }) return
    throw PurchaseFailure(PurchaseFailureCode.Line.COST_NOT_POSITIVE, POSITIVE_COST_MESSAGE)
  }

  companion object {
    const val ADD_LINE_MESSAGE = "Add at least one product before placing the order."
    const val POSITIVE_COST_MESSAGE = "Enter a cost greater than zero for every line before placing the order."
    const val DUPLICATE_PRODUCT_MESSAGE = "A purchase can have only one line for each product."
    const val PRODUCT_UNAVAILABLE_MESSAGE =
      "A product in this purchase is no longer available. Remove it and choose the product again."
  }
}
