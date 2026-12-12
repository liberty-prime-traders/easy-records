package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionLineChangeApplier(
  private val purchaseSessionLineChangeContextBuilder: PurchaseSessionLineChangeContextBuilder,
) {

  fun applyAdditionsAndUpdates(
    session: PurchaseSession,
    lineRequestDto: PurchaseSessionLineRequestDto,
    linesByKey: Map<UUID, PurchaseSessionLine>,
  ): PurchaseSession {
    val context = purchaseSessionLineChangeContextBuilder.buildContext(
      additions = lineRequestDto.additions,
      updates = lineRequestDto.updates,
      linesByKey = linesByKey,
    )
    val newLines = lineRequestDto.additions.map { addition ->
      val productSummary = context.productSummariesById.getValue(addition.locationProductId)
      PurchaseSessionLine(
        identity = PurchaseSessionLineIdentity.mintFresh(),
        referenceNumber = null,
        locationProductId = addition.locationProductId,
        productLabel = productSummary.label,
        productPrintLabel = productSummary.printLabel,
        baseUnitId = productSummary.baseUnitId,
        userProvidedQuantityOrdered = addition.userProvidedQuantityOrdered.toBigDecimal(),
        unitId = addition.unitId ?: productSummary.baseUnitId,
        storageUnitsPerUserProvidedUnit =
          context.storageUnitsPerUserProvidedUnitByLocationProductId.getValue(addition.locationProductId),
        unitCost = (addition.unitCost ?: Money.ZERO).toBigDecimal(),
      )
    }
    val updatesByLineKey = lineRequestDto.updates.associateBy { it.identity.key() }
    val updatedLines = session.lines.map { existingLine ->
      val update = updatesByLineKey[existingLine.identity.key()] ?: return@map existingLine
      existingLine.copy(
        userProvidedQuantityOrdered = update.userProvidedQuantityOrdered.toBigDecimal(),
        unitId = update.unitId,
        storageUnitsPerUserProvidedUnit = context.newStorageUnitsPerUserProvidedUnitByLineKey[existingLine.identity.key()]
          ?: existingLine.storageUnitsPerUserProvidedUnit,
        unitCost = update.unitCost.toBigDecimal(),
      )
    }
    return session.copy(lines = updatedLines + newLines)
  }

  fun removeLines(session: PurchaseSession, removals: List<PurchaseSessionLineIdentity>): PurchaseSession {
    val removedLineKeys = removals.map { it.key() }.distinct()
    if (removedLineKeys.isEmpty()) return session
    val lineKeys = session.lines.map { it.identity.key() }.toSet()
    val unknownRemovedLineKeys = removedLineKeys.filterNot { lineKeys.contains(it) }
    if (unknownRemovedLineKeys.isNotEmpty()) {
      throw LibertyGenericException("Attempted to remove a line that is not in the purchase session")
    }
    val removedPersistedLineIds = session.lines
      .filter { it.identity.key() in removedLineKeys }
      .mapNotNull { it.identity.id }
    return session.copy(
      lines = session.lines.filterNot { it.identity.key() in removedLineKeys },
      removedLineIds = session.removedLineIds + removedPersistedLineIds,
    )
  }
}
