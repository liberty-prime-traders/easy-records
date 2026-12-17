package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Mints a new unsaved session from any existing purchase. The copy keeps the supplier,
 * notes and line costs, but clears the order date, ordered-by user and all persisted
 * identities so saving creates a new purchase rather than updating the source.
 */
@Component
class PurchaseSessionCopier(
  private val purchaseDraftSnapshotFetcher: PurchaseDraftSnapshotFetcher,
) {

  fun copyFromPurchase(sessionId: UUID, sourcePurchaseId: UUID): PurchaseSession {
    val source = purchaseDraftSnapshotFetcher.getDraftSnapshot(sourcePurchaseId)
    return PurchaseSessionBuilder(sessionId)
      .withHeader(
        PurchaseSessionHeader(
          supplierId = source.supplierId,
          supplierName = source.supplierName,
          notes = source.notes,
          dateOrdered = null,
          orderedById = null,
          orderedByName = null,
        )
      )
      .withLines(
        source.lines.map { line ->
          PurchaseSessionLine(
            identity = PurchaseSessionLineIdentity.mintFresh(),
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
