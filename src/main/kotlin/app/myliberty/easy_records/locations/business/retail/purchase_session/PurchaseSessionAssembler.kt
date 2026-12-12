package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import org.springframework.stereotype.Component

@Component
class PurchaseSessionAssembler {

  fun buildResponse(
    session: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto> = emptyList(),
  ): PurchaseSessionResponseDto = PurchaseSessionResponseDto(
    sessionId = session.sessionId,
    locationId = session.locationId,
    purchaseId = session.purchaseId,
    referenceNumber = session.referenceNumber,
    purchaseStatus = session.originalPurchaseStatus,
    supplierId = session.header.supplierId,
    supplierName = session.header.supplierName,
    notes = session.header.notes,
    dateOrdered = session.header.dateOrdered,
    orderedById = session.header.orderedById,
    orderedByName = session.header.orderedByName,
    createdById = session.createdById,
    createdAt = session.createdAt,
    lastUpdatedAt = session.lastUpdatedAt,
    lastAccessedById = session.lastAccessedById,
    lastAccessedAt = session.lastAccessedAt,
    orderedTotal = session.orderedTotal(),
    lineCount = session.lines.size,
    lines = session.lines.map { line ->
      PurchaseSessionLineResponseDto(
        id = line.identity.id,
        transientId = line.identity.transientId,
        referenceNumber = line.referenceNumber,
        locationProductId = line.locationProductId,
        productLabel = line.productLabel,
        productPrintLabel = line.productPrintLabel,
        baseUnitId = line.baseUnitId,
        userProvidedQuantityOrdered = line.userProvidedQuantityOrdered,
        unitId = line.unitId,
        storageUnitsPerUserProvidedUnit = line.storageUnitsPerUserProvidedUnit,
        unitCost = line.unitCost,
        lineTotal = line.lineTotal(),
      )
    },
    refusedBarcodes = refusedBarcodes,
  )

  fun buildSummaries(sessions: List<PurchaseSession>): List<PurchaseSessionSummaryDto> =
    sessions.map { session ->
      PurchaseSessionSummaryDto(
        sessionId = session.sessionId,
        purchaseId = session.purchaseId,
        referenceNumber = session.referenceNumber,
        supplierId = session.header.supplierId,
        supplierName = session.header.supplierName,
        lineCount = session.lines.size,
        orderedTotal = session.orderedTotal(),
        createdById = session.createdById,
        createdAt = session.createdAt,
        lastUpdatedAt = session.lastUpdatedAt,
        lastAccessedById = session.lastAccessedById,
        lastAccessedAt = session.lastAccessedAt,
      )
    }
}
