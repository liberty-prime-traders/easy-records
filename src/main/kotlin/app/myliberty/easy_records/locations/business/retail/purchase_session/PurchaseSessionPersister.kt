package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseCreateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseLineCreateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.springframework.stereotype.Component
import java.util.Optional

@Component
class PurchaseSessionPersister(
  private val purchaseService: PurchaseService,
) {

  fun saveDraft(session: PurchaseSession) =
    if (session.purchaseId == null) {
      purchaseService.createDraft(toCreateDto(session))
    } else {
      purchaseService.updateDraft(toUpdateDto(session))
    }

  fun placeOrder(session: PurchaseSession) =
    if (session.purchaseId == null) {
      purchaseService.createOrder(toCreateDto(session))
    } else {
      purchaseService.convertDraftToOrder(toUpdateDto(session))
    }

  private fun toCreateDto(session: PurchaseSession): PurchaseCreateDto {
    val persistedLine = session.lines.firstOrNull { it.identity.isPersisted() }
    if (persistedLine != null) {
      throw LibertyGenericException(
        "Purchase session ${session.sessionId} has a saved line but no purchase; reopen the purchase before saving"
      )
    }
    return PurchaseCreateDto(
      supplierId = session.header.supplierId,
      notes = session.header.notes,
      dateOrdered = session.header.dateOrdered,
      orderedById = session.header.orderedById,
      linesToAdd = session.lines.map { line -> toLineCreateDto(line) },
    )
  }

  private fun toUpdateDto(session: PurchaseSession): PurchaseUpdateDto = PurchaseUpdateDto(
    id = session.purchaseId
      ?: throw LibertyGenericException("Purchase session ${session.sessionId} is not linked to a purchase"),
    supplierId = session.header.supplierId,
    notes = Optional.ofNullable(session.header.notes),
    dateOrdered = Optional.ofNullable(session.header.dateOrdered),
    orderedById = Optional.ofNullable(session.header.orderedById),
    linesToAdd = session.lines.filterNot { it.identity.isPersisted() }.map { line -> toLineCreateDto(line) },
    linesToUpdate = session.lines.filter { it.identity.isPersisted() }.map { line -> toLineUpdateDto(line) },
    linesToRemove = session.removedLineIds,
  )

  private fun toLineCreateDto(line: PurchaseSessionLine) = PurchaseLineCreateDto(
    locationProductId = line.locationProductId,
    userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(line.userProvidedQuantityOrdered),
    unitId = line.unitId,
    unitCost = Money.of(line.unitCost),
  )

  private fun toLineUpdateDto(line: PurchaseSessionLine) = PurchaseLineUpdateDto(
    id = line.identity.id
      ?: throw LibertyGenericException("A purchase line update needs a saved line id"),
    userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(line.userProvidedQuantityOrdered),
    unitId = line.unitId,
    unitCost = Money.of(line.unitCost),
  )
}
