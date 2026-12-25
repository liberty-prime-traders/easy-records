package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionCopier(
  private val purchaseDraftSnapshotFetcher: PurchaseDraftSnapshotFetcher,
) {

  fun copyFromPurchase(sessionId: UUID, sourcePurchaseId: UUID): PurchaseSession {
    val sourcePurchase = purchaseDraftSnapshotFetcher.getDraftSnapshot(sourcePurchaseId)
    return PurchaseSessionBuilder(sessionId)
      .withHeader(
        PurchaseSessionHeader(
          supplierId = sourcePurchase.supplierId,
          supplierName = sourcePurchase.supplierName,
          notes = sourcePurchase.notes,
          dateOrdered = null,
          orderedById = null,
          orderedByName = null,
        )
      )
      .withLines(
        sourcePurchase.lines.map { line ->
          PurchaseSessionLine(
            identity = PurchaseSessionLineIdentity.mintFreshIdentity(),
            referenceNumber = null,
            locationProductId = line.locationProductId,
            productLabel = line.productLabel,
            productPrintLabel = line.productPrintLabel,
            baseUnitId = line.baseUnitId,
            userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
            unitId = line.unitId,
            storageUnitsPerUserProvidedUnit = line.storageUnitsPerUserProvidedUnit,
            unitCost = line.unitCost,
          )
        }
      )
      .build()
  }
}
