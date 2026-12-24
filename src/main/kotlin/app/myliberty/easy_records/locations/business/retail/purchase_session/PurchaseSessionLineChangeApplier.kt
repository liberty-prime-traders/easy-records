package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Money
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class PurchaseSessionLineChangeApplier(
  private val purchaseSessionLineChangeContextBuilder: PurchaseSessionLineChangeContextBuilder,
) {

  fun applyAdditionsAndUpdates(
    session: PurchaseSession,
    purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
    linesByKey: Map<UUID, PurchaseSessionLine>,
  ): PurchaseSession {
    val context = purchaseSessionLineChangeContextBuilder.buildContext(
      additions = purchaseSessionLineRequestDto.additions,
      updates = purchaseSessionLineRequestDto.updates,
      linesByKey = linesByKey,
    )
    val newLines = purchaseSessionLineRequestDto.additions.map { addition ->
      val productSummary = context.productSummariesById.getValue(addition.locationProductId)
      PurchaseSessionLine(
        identity = PurchaseSessionLineIdentity.mintFreshIdentity(),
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
    val updatesByLineKey = purchaseSessionLineRequestDto.updates.associateBy { it.identity.key() }
    val updatedLines = session.lines.map { existingLine ->
      val update = updatesByLineKey[existingLine.identity.key()] ?: return@map existingLine
      val existingLineKey = existingLine.identity.key()
      val newStorageUnitsPerUserProvidedUnit =
        context.newStorageUnitsPerUserProvidedUnitByLineKey[existingLineKey]
      existingLine.copy(
        userProvidedQuantityOrdered = update.userProvidedQuantityOrdered.toBigDecimal(),
        unitId = update.unitId,
        storageUnitsPerUserProvidedUnit =
          newStorageUnitsPerUserProvidedUnit ?: existingLine.storageUnitsPerUserProvidedUnit,
        unitCost = update.unitCost.toBigDecimal(),
      )
    }
    return session.copy(lines = updatedLines + newLines)
  }

  fun removeLines(
    session: PurchaseSession,
    removedLineIdentities: List<PurchaseSessionLineIdentity>,
  ): PurchaseSession {
    val removedLineKeys = removedLineIdentities.map { it.key() }.distinct()
    if (removedLineKeys.isEmpty()) return session
    val lineKeys = session.lines.map { it.identity.key() }.toSet()
    val unknownRemovedLineKeys = removedLineKeys.filterNot { lineKeys.contains(it) }
    if (unknownRemovedLineKeys.isNotEmpty()) {
      throw PurchaseFailure(
        PurchaseFailureCode.Line.REMOVE_NOT_FOUND,
        "A product you removed is no longer in this purchase. Refresh the page and try again."
      )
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
