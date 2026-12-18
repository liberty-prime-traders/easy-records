package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionValidator(
  private val locationProductService: LocationProductService,
) {

  /** Structural validation that runs on every mutation, before the session is stored. */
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
    if (!session.mutable()) {
      throw LibertyGenericException(
        "Purchase session ${session.sessionId} belongs to a ${session.originalPurchaseStatus} purchase and cannot be changed"
      )
    }
  }

  fun guardLocation(session: PurchaseSession) {
    if (session.locationId != SessionContextProvider.getLocationId()) {
      throw LibertyGenericException(
        "Purchase session ${session.sessionId} belongs to another location"
      )
    }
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
    locationProductService.guardAllActive(session.lines.map { it.locationProductId })
  }

  fun guardUpdatesTargetExistingLines(
    updates: List<PurchaseSessionLineUpdateDto>,
    linesByKey: Map<UUID, PurchaseSessionLine>,
  ) {
    val unknownUpdateKeys = updates.map { it.identity.key() }.filterNot { linesByKey.containsKey(it) }
    if (unknownUpdateKeys.isNotEmpty()) {
      throw LibertyGenericException("Attempted to update a line that is not in the purchase session")
    }
  }

  fun guardNoDuplicateProductsAfterAdditions(
    session: PurchaseSession,
    additions: List<PurchaseSessionLineAddDto>,
    removals: List<SessionIdentity>,
  ) {
    val removedLineKeys = removals.map { it.key() }.toSet()
    val keptProductIds = session.lines
      .filterNot { it.identity.key() in removedLineKeys }
      .map { it.locationProductId }
    val resultingProductIds = keptProductIds + additions.map { it.locationProductId }
    if (resultingProductIds.size != resultingProductIds.toSet().size) {
      throw LibertyGenericException("A purchase cannot have more than one line for the same product.")
    }
  }

  fun guardNoDuplicateProducts(lines: List<PurchaseSessionLine>) {
    val productIds = lines.map { it.locationProductId }
    if (productIds.size != productIds.toSet().size) {
      throw LibertyGenericException("A purchase cannot have more than one line for the same product.")
    }
  }

  fun guardHasLines(lines: List<PurchaseSessionLine>) {
    if (lines.isEmpty()) {
      throw LibertyGenericException("An order must have at least one item.")
    }
  }

  fun guardPositiveUnitCosts(lines: List<PurchaseSessionLine>) {
    if (lines.any { it.unitCost.signum() <= 0 }) {
      throw LibertyGenericException("Line unit cost must be positive.")
    }
  }
}
