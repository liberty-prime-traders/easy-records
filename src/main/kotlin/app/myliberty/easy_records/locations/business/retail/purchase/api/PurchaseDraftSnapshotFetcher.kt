package app.myliberty.easy_records.locations.business.retail.purchase.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.PurchaseLineRepository
import app.myliberty.easy_records.locations.business.retail.purchase.PurchaseRepository
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class PurchaseDraftSnapshotFetcher(
  private val purchaseRepository: PurchaseRepository,
  private val purchaseLineRepository: PurchaseLineRepository,
  private val locationProductDataFetcher: LocationProductDataFetcher,
  private val contactService: ContactService,
  private val userQualifier: UserQualifier,
) {

  fun getDraftSnapshot(purchaseId: UUID): PurchaseDraftSnapshotDto {
    val purchase = findPurchase(purchaseId)
    val lines = purchaseLineRepository.findByPurchaseId(purchaseId)
    val productSummaries = locationProductDataFetcher.findSummaryByIds(lines.map { it.locationProductId })
    val supplierName = contactService.getContactById(purchase.supplierId).identity.displayName
    return PurchaseDraftSnapshotDto(
      id = purchase.requiredId(),
      referenceNumber = purchase.requiredReference(),
      supplierId = purchase.supplierId,
      supplierName = supplierName,
      purchaseStatus = purchase.purchaseStatus,
      notes = purchase.notes,
      dateOrdered = purchase.dateOrdered,
      orderedById = purchase.orderedById,
      orderedByName = userQualifier.getUserFullName(purchase.orderedById),
      lines = lines.map { line ->
        val productSummary = productSummaries.getValue(line.locationProductId)
        PurchaseDraftLineSnapshotDto(
          id = line.requiredId(),
          referenceNumber = line.requiredReference(),
          locationProductId = line.locationProductId,
          productLabel = productSummary.label,
          productPrintLabel = productSummary.printLabel,
          baseUnitId = productSummary.baseUnitId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
          unitId = line.unitId,
          storageUnitsPerUserProvidedUnit = line.storageUnitsPerUserProvidedUnit,
          unitCost = line.unitCost,
          lineTotal = line.getTotalCost(),
        )
      },
    )
  }

  fun getDraftState(purchaseId: UUID): PurchaseDraftStateDto {
    val purchase = findPurchase(purchaseId)
    val lines = purchaseLineRepository.findByPurchaseId(purchaseId)
    return PurchaseDraftStateDto(
      supplierId = purchase.supplierId,
      purchaseStatus = purchase.purchaseStatus,
      notes = purchase.notes,
      dateOrdered = purchase.dateOrdered,
      orderedById = purchase.orderedById,
      lines = lines.map { line ->
        PurchaseDraftLineStateDto(
          id = line.requiredId(),
          locationProductId = line.locationProductId,
          userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
          unitId = line.unitId,
          unitCost = line.unitCost,
        )
      },
    )
  }

  private fun findPurchase(purchaseId: UUID) =
    purchaseRepository.findById(purchaseId)
      .orElseThrow {
        LibertyGenericException("This purchase could not be found. Refresh the Purchases list and try again.")
      }
}
