package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionUiOptions
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import org.springframework.stereotype.Component
import java.time.Duration

@Component
class PurchaseSessionAssembler(
  private val locationProductDataFetcher: LocationProductDataFetcher,
  private val userQualifier: UserQualifier,
) {

  fun buildResponse(
    session: PurchaseSession,
    refusedBarcodes: List<RefusedBarcodeDto> = emptyList(),
  ): PurchaseSessionResponseDto {
    val inactiveLocationProductIds = locationProductDataFetcher.findInactiveIds(
      session.lines.map { it.locationProductId }.toSet()
    )
    return PurchaseSessionResponseDto(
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
      createdByName = userQualifier.getCreatorFullName(session.createdById),
      createdAt = session.createdAt,
      lastUpdatedAt = session.lastUpdatedAt,
      lastAccessedById = session.lastAccessedById,
      lastAccessedByName = userQualifier.getCreatorFullName(session.lastAccessedById),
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
          productActive = line.locationProductId !in inactiveLocationProductIds,
        )
      },
      uiOptions = PurchaseSessionUiOptions(
        showActiveUserWarning = showActiveUserWarning(session),
      ),
      refusedBarcodes = refusedBarcodes,
    )
  }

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
        createdByName = userQualifier.getCreatorFullName(session.createdById),
        createdAt = session.createdAt,
        lastUpdatedAt = session.lastUpdatedAt,
        lastAccessedById = session.lastAccessedById,
        lastAccessedByName = userQualifier.getCreatorFullName(session.lastAccessedById),
        lastAccessedAt = session.lastAccessedAt,
      )
    }

  private fun showActiveUserWarning(session: PurchaseSession): Boolean {
    if (session.lastAccessedById == SessionContextProvider.getUserId()) return false
    val now = DateTimes.Offset.Now.organization()
    return Duration.between(session.lastAccessedAt, now) <= ACTIVE_WARNING_WINDOW
  }

  private companion object {
    val ACTIVE_WARNING_WINDOW: Duration = Duration.ofSeconds(300)
  }
}
