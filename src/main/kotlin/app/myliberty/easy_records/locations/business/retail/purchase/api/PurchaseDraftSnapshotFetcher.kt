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
    val purchase = purchaseRepository.findById(purchaseId)
      .orElseThrow { LibertyGenericException("Purchase $purchaseId not found") }
    val lines = purchaseLineRepository.findByPurchaseId(purchaseId)
    val productSummaries = locationProductDataFetcher.findSummaryByIds(lines.map { it.locationProductId })
    val supplierName = contactService.getContactsById()[purchase.supplierId]?.identity?.displayName
    return PurchaseDraftSnapshotDto(
      id = purchase.id!!,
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
          id = line.id!!,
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
}
