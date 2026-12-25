package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionLoader(
  private val purchaseDraftSnapshotFetcher: PurchaseDraftSnapshotFetcher,
  private val contactService: ContactService,
) {

  fun loadFromDraft(sessionId: UUID, purchaseId: UUID): PurchaseSession {
    val snapshot = purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)
    if (snapshot.purchaseStatus != PurchaseStatus.DRAFT) {
      throw PurchaseFailure(
        PurchaseFailureCode.Purchase.NOT_A_DRAFT,
        "Purchase ${snapshot.referenceNumber} is no longer a draft. Open it from the Purchases list to view it."
      )
    }
    return PurchaseSessionBuilder(sessionId)
      .linkedToPurchase(snapshot.id, snapshot.referenceNumber, snapshot.purchaseStatus)
      .withHeader(
        PurchaseSessionHeader(
          supplierId = snapshot.supplierId,
          supplierName = snapshot.supplierName,
          notes = snapshot.notes,
          dateOrdered = snapshot.dateOrdered,
          orderedById = snapshot.orderedById,
          orderedByName = snapshot.orderedByName,
        )
      )
      .withLines(
        snapshot.lines.map { line ->
          PurchaseSessionLine(
            identity = PurchaseSessionLineIdentity.persisted(line.id),
            referenceNumber = line.referenceNumber,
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
      .copy(purchaseSignature = PurchaseDraftSignature.of(snapshot))
  }

  fun newSession(sessionId: UUID, supplierId: UUID): PurchaseSession {
    val supplier = contactService.requireActiveSupplier(supplierId)
    return PurchaseSessionBuilder(sessionId)
      .withHeader(
        PurchaseSessionHeader(
          supplierId = supplier.id,
          supplierName = supplier.identity.displayName,
          notes = null,
          dateOrdered = null,
          orderedById = null,
          orderedByName = null,
        )
      )
      .build()
  }
}
