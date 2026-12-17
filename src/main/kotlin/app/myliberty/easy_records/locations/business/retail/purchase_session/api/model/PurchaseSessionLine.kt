package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.util.business.Decimals
import java.math.BigDecimal
import java.util.UUID

data class PurchaseSessionLine(
  val identity: SessionIdentity,
  val referenceNumber: String?,
  val locationProductId: UUID,
  val productLabel: String,
  val productPrintLabel: String,
  val baseUnitId: UUID,
  val userProvidedQuantityOrdered: BigDecimal,
  val unitId: UUID,
  val storageUnitsPerUserProvidedUnit: Long,
  val unitCost: BigDecimal,
) {

  fun lineTotal(): BigDecimal = Decimals.MoneyScale.multiply(unitCost, userProvidedQuantityOrdered)
}
