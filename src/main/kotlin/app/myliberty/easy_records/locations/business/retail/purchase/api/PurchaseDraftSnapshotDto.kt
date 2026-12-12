package app.myliberty.easy_records.locations.business.retail.purchase.api

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

/**
 * The header and lines of a purchase at the moment a purchase session is opened.
 * The session stores a copy and only writes back through [PurchaseService].
 */
data class PurchaseDraftSnapshotDto(
  val id: UUID,
  val referenceNumber: String,
  val supplierId: UUID,
  val supplierName: String?,
  val purchaseStatus: PurchaseStatus,
  val notes: String?,
  val dateOrdered: OffsetDateTime?,
  val orderedById: UUID?,
  val orderedByName: String?,
  val lines: List<PurchaseDraftLineSnapshotDto>,
)

data class PurchaseDraftLineSnapshotDto(
  val id: UUID,
  val referenceNumber: String,
  val locationProductId: UUID,
  val productLabel: String,
  val productPrintLabel: String,
  val baseUnitId: UUID,
  val userProvidedQuantityOrdered: BigDecimal,
  val unitId: UUID,
  val storageUnitsPerUserProvidedUnit: Long,
  val unitCost: BigDecimal,
  val lineTotal: BigDecimal,
)
