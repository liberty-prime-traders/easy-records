package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftStateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import java.math.BigDecimal
import java.util.UUID

data class PurchaseDraftSignature(
  val supplierId: UUID,
  val notes: String?,
  val dateOrderedEpochSecond: Long?,
  val orderedById: UUID?,
  val purchaseStatus: PurchaseStatus,
  val lines: List<PurchaseDraftLineSignature>,
) {

  companion object {

    fun of(session: PurchaseSession): PurchaseDraftSignature = PurchaseDraftSignature(
      supplierId = session.header.supplierId,
      notes = session.header.notes,
      dateOrderedEpochSecond = session.header.dateOrdered?.toInstant()?.epochSecond,
      orderedById = session.header.orderedById,
      purchaseStatus = session.originalPurchaseStatus,
      lines = session.lines.map { line ->
        val lineId = line.identity.id
          ?: throw IllegalStateException("A draft signature needs persisted lines")
        PurchaseDraftLineSignature(
          id = lineId,
          locationProductId = line.locationProductId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered.stripTrailingZeros(),
          unitId = line.unitId,
          unitCost = line.unitCost.stripTrailingZeros(),
        )
      }.sortedBy { it.id },
    )

    fun of(snapshot: PurchaseDraftSnapshotDto): PurchaseDraftSignature = PurchaseDraftSignature(
      supplierId = snapshot.supplierId,
      notes = snapshot.notes,
      dateOrderedEpochSecond = snapshot.dateOrdered?.toInstant()?.epochSecond,
      orderedById = snapshot.orderedById,
      purchaseStatus = snapshot.purchaseStatus,
      lines = snapshot.lines.map { line ->
        PurchaseDraftLineSignature(
          id = line.id,
          locationProductId = line.locationProductId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered.stripTrailingZeros(),
          unitId = line.unitId,
          unitCost = line.unitCost.stripTrailingZeros(),
        )
      }.sortedBy { it.id },
    )

    fun of(draftState: PurchaseDraftStateDto): PurchaseDraftSignature = PurchaseDraftSignature(
      supplierId = draftState.supplierId,
      notes = draftState.notes,
      dateOrderedEpochSecond = draftState.dateOrdered?.toInstant()?.epochSecond,
      orderedById = draftState.orderedById,
      purchaseStatus = draftState.purchaseStatus,
      lines = draftState.lines.map { line ->
        PurchaseDraftLineSignature(
          id = line.id,
          locationProductId = line.locationProductId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered.stripTrailingZeros(),
          unitId = line.unitId,
          unitCost = line.unitCost.stripTrailingZeros(),
        )
      }.sortedBy { it.id },
    )
  }
}

data class PurchaseDraftLineSignature(
  val id: UUID,
  val locationProductId: UUID,
  val userProvidedQuantityOrdered: BigDecimal,
  val unitId: UUID,
  val unitCost: BigDecimal,
)
