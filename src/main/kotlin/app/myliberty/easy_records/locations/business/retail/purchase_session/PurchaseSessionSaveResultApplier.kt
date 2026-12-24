package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity

object PurchaseSessionSaveResultApplier {

  fun apply(session: PurchaseSession, purchaseResponseDto: PurchaseResponseDto): PurchaseSession {
    val applied = session.copy(
      purchaseId = purchaseResponseDto.id,
      referenceNumber = purchaseResponseDto.referenceNumber,
      originalPurchaseStatus = purchaseResponseDto.purchaseStatus,
      header = session.header.copy(
        supplierId = purchaseResponseDto.supplierId,
        supplierName = purchaseResponseDto.supplierName,
        notes = purchaseResponseDto.notes,
        dateOrdered = purchaseResponseDto.dateOrdered,
        orderedById = purchaseResponseDto.orderedById,
        orderedByName = purchaseResponseDto.orderedBy,
      ),
      lines = purchaseResponseDto.lines.map { line ->
        PurchaseSessionLine(
          identity = PurchaseSessionLineIdentity.persisted(line.id),
          referenceNumber = line.referenceNumber,
          locationProductId = line.locationProduct.id,
          productLabel = line.locationProduct.label,
          productPrintLabel = line.locationProduct.printLabel,
          baseUnitId = line.locationProduct.baseUnitId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
          unitId = line.unitId,
          storageUnitsPerUserProvidedUnit = line.storageUnitsPerUserProvidedUnit,
          unitCost = line.unitCost,
        )
      },
      removedLineIds = emptySet(),
    )
    return applied.copy(
      purchaseSignature = if (applied.originalPurchaseStatus == PurchaseStatus.DRAFT) {
        PurchaseDraftSignature.of(applied)
      } else {
        null
      }
    )
  }
}
