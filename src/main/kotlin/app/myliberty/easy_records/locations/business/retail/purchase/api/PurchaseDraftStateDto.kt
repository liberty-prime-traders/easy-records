package app.myliberty.easy_records.locations.business.retail.purchase.api

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class PurchaseDraftStateDto(
  val supplierId: UUID,
  val purchaseStatus: PurchaseStatus,
  val notes: String?,
  val dateOrdered: OffsetDateTime?,
  val orderedById: UUID?,
  val lines: List<PurchaseDraftLineStateDto>,
)

data class PurchaseDraftLineStateDto(
  val id: UUID,
  val locationProductId: UUID,
  val userProvidedQuantityOrdered: BigDecimal,
  val unitId: UUID,
  val unitCost: BigDecimal,
)
