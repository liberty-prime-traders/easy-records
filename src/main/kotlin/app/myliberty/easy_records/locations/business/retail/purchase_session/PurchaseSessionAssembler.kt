package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionHeaderResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionSummaryDto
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
    val inactiveProductLocationProductIds = locationProductDataFetcher.findInactiveIds(
      session.lines.map { it.locationProductId }.toSet()
    )
    val creatorNamesById = userQualifier.getCreatorFullNames(
      setOf(session.createdById, session.lastAccessedById)
    )
    return PurchaseSessionResponseDto(
      id = session.sessionId,
      purchaseId = session.purchaseId,
      referenceNumber = session.referenceNumber,
      purchaseStatus = session.originalPurchaseStatus,
      header = PurchaseSessionHeaderResponseDto(
        supplierId = session.header.supplierId,
        supplierName = session.header.supplierName,
        notes = session.header.notes,
        dateOrdered = session.header.dateOrdered,
        orderedById = session.header.orderedById,
        orderedBy = session.header.orderedByName,
      ),
      createdBy = creatorNamesById.getValue(session.createdById),
      lastUpdatedAt = session.lastUpdatedAt,
      lastAccessedBy = creatorNamesById.getValue(session.lastAccessedById),
      lastAccessedAt = session.lastAccessedAt,
      orderedTotal = session.orderedTotal(),
      lines = session.lines.map { line ->
        PurchaseSessionLineResponseDto(
          identity = line.identity,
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
          productActive = line.locationProductId !in inactiveProductLocationProductIds,
        )
      },
      uiOptions = PurchaseSessionUiOptionsBuilder.build(
        session = session,
        inactiveLocationProductIds = inactiveProductLocationProductIds,
        showActiveUserWarning = showActiveUserWarning(session),
      ),
      refusedBarcodes = refusedBarcodes,
    )
  }

  fun buildSummaries(sessions: List<PurchaseSession>): List<PurchaseSessionSummaryDto> {
    val creatorNamesById = userQualifier.getCreatorFullNames(
      sessions.flatMap { session -> listOf(session.createdById, session.lastAccessedById) }.toSet()
    )
    return sessions.map { session ->
      PurchaseSessionSummaryDto(
        id = session.sessionId,
        createdBy = creatorNamesById.getValue(session.createdById),
        createdAt = session.createdAt,
        lastUpdatedAt = session.lastUpdatedAt,
        lastAccessedBy = creatorNamesById.getValue(session.lastAccessedById),
        lastAccessedAt = session.lastAccessedAt,
        supplierId = session.header.supplierId,
        supplierName = session.header.supplierName,
        lineCount = session.lines.size,
        orderedTotal = session.orderedTotal(),
      )
    }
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
