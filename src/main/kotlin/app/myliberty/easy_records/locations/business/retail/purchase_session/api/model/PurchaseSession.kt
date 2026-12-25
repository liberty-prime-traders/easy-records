package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.util.business.DateTimes
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class PurchaseSession(
  val sessionId: UUID,
  val locationId: UUID,
  val purchaseId: UUID?,
  val referenceNumber: String?,
  val originalPurchaseStatus: PurchaseStatus,
  val createdById: UUID,
  val createdAt: OffsetDateTime,
  val lastUpdatedAt: OffsetDateTime,
  val lastAccessedById: UUID,
  val lastAccessedAt: OffsetDateTime,
  val header: PurchaseSessionHeader,
  val lines: List<PurchaseSessionLine>,
  val removedLineIds: Set<UUID> = emptySet(),
  val lastProcessedScanBatchId: UUID? = null,
  val purchaseSignature: PurchaseDraftSignature? = null,
  val sessionRef: Long? = null,
) {

  fun mutable(): Boolean = originalPurchaseStatus == PurchaseStatus.DRAFT

  fun withSessionRef(allocateSessionRef: () -> Long): PurchaseSession =
    if (sessionRef != null) this else copy(sessionRef = allocateSessionRef())

  fun markTouched(userId: UUID): PurchaseSession {
    val now = DateTimes.Offset.Now.organization()
    return copy(lastUpdatedAt = now, lastAccessedById = userId, lastAccessedAt = now)
  }

  fun markVisited(userId: UUID): PurchaseSession =
    copy(lastAccessedById = userId, lastAccessedAt = DateTimes.Offset.Now.organization())

  fun orderedTotal(): BigDecimal = lines.fold(BigDecimal.ZERO) { total, line ->
    total.add(line.lineTotal())
  }
}
