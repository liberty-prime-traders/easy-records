package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseSessionHeaderHandler(
  private val purchaseSessionStore: PurchaseSessionStore,
  private val purchaseSessionValidator: PurchaseSessionValidator,
  private val purchaseSessionUpdateFinalizer: PurchaseSessionUpdateFinalizer,
  private val purchaseSessionLock: PurchaseSessionLock,
  private val contactService: ContactService,
  private val userQualifier: UserQualifier,
) {

  fun update(
    sessionId: UUID,
    purchaseSessionHeaderUpdateDto: PurchaseSessionHeaderUpdateDto,
  ): PurchaseSessionResponseDto =
    purchaseSessionLock.withLock(sessionId) {
      val session = purchaseSessionStore.load(sessionId)
      purchaseSessionValidator.guardLocation(session)
      purchaseSessionValidator.guardMutable(session)
      purchaseSessionUpdateFinalizer.finalize(
        session.copy(header = applyTo(session.header, purchaseSessionHeaderUpdateDto)),
        PurchaseSessionActivity(PurchaseActivityAction.HEADER_UPDATED),
      )
    }

  private fun applyTo(
    header: PurchaseSessionHeader,
    purchaseSessionHeaderUpdateDto: PurchaseSessionHeaderUpdateDto,
  ): PurchaseSessionHeader {
    val requestedSupplierId = purchaseSessionHeaderUpdateDto.supplierId
    val supplierId = requestedSupplierId ?: header.supplierId
    val supplierName = requestedSupplierId
      ?.let { changedSupplierId -> contactService.requireActiveSupplier(changedSupplierId).identity.displayName }
      ?: header.supplierName
    val changedOrderedById = purchaseSessionHeaderUpdateDto.orderedById
    val orderedById = if (changedOrderedById != null) {
      changedOrderedById.orElse(null)
    } else {
      header.orderedById
    }
    val orderedByName = if (changedOrderedById != null) {
      userQualifier.getUserFullName(orderedById)
    } else {
      header.orderedByName
    }
    val changedNotes = purchaseSessionHeaderUpdateDto.notes
    val changedDateOrdered = purchaseSessionHeaderUpdateDto.dateOrdered
    return header.copy(
      supplierId = supplierId,
      supplierName = supplierName,
      notes = if (changedNotes != null) changedNotes.orElse(null) else header.notes,
      dateOrdered = if (changedDateOrdered != null) changedDateOrdered.orElse(null) else header.dateOrdered,
      orderedById = orderedById,
      orderedByName = orderedByName,
    )
  }
}
