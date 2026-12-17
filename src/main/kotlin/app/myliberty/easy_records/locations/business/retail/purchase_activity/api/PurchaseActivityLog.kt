package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityEntity
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityRepository
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseActivityLog(
    private val purchaseActivityRepository: PurchaseActivityRepository,
    private val userQualifier: UserQualifier,
) {

    @TransactionalOnLocationSchema(readOnly = true)
    fun entriesFor(sessionId: UUID, purchaseId: UUID?): List<PurchaseActivityEntry> {
        val sessionRows = purchaseActivityRepository.findBySessionId(sessionId)
            .filter { row -> purchaseId == null || row.purchaseId == null || row.purchaseId == purchaseId }
        val purchaseRows = purchaseId?.let { purchaseActivityRepository.findByPurchaseId(it) }.orEmpty()
        return (sessionRows + purchaseRows)
            .distinctBy { it.id }
            .sortedWith(NEWEST_FIRST)
            .map { it.toEntry() }
    }

    // The draft a session's first save created, found even when the session store lost that save.
    @TransactionalOnLocationSchema(readOnly = true)
    fun draftPurchaseIdOfSession(sessionId: UUID): UUID? =
        purchaseActivityRepository
            .findSavedPurchaseIds(sessionId, PurchaseActivityAction.DRAFT_SAVED, PurchaseActivityOutcome.SUCCEEDED)
            .singleOrNull()

    @TransactionalOnLocationSchema(readOnly = true)
    fun orderedPurchaseIdOfSession(sessionId: UUID): UUID? =
        purchaseActivityRepository
            .findSavedPurchaseIds(sessionId, PurchaseActivityAction.PURCHASE_ORDERED, PurchaseActivityOutcome.SUCCEEDED)
            .singleOrNull()

    private fun PurchaseActivityEntity.toEntry() = PurchaseActivityEntry(
        id = id!!,
        action = action,
        outcome = outcome,
        failureCode = failureCode,
        failureMessage = failureMessage,
        details = details,
        createdOn = requiredCreatedOn(),
        createdById = requiredCreatedById(),
        createdByName = userQualifier.getCreatorFullName(requiredCreatedById()),
    )

    private companion object {
        val NEWEST_FIRST: Comparator<PurchaseActivityEntity> =
            compareByDescending<PurchaseActivityEntity> { it.createdOn }.thenByDescending { it.referenceNumber }
    }
}
