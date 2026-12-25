package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityEntity
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityRepository
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PurchaseActivityLog(
  private val purchaseActivityRepository: PurchaseActivityRepository,
  private val userQualifier: UserQualifier,
) {

  @TransactionalOnLocationSchema(readOnly = true)
  fun entriesFor(
    sessionId: UUID,
    purchaseId: UUID?,
    limit: Int = DEFAULT_LIMIT,
  ): List<PurchaseActivityEntry> {
    val boundedLimit = limit.coerceIn(1, MAXIMUM_LIMIT)
    val rowsNewestFirst = purchaseActivityRepository.findActivityFor(
      sessionId = sessionId,
      purchaseId = purchaseId,
      pageable = PageRequest.of(0, boundedLimit),
    )
    val creatorIds = rowsNewestFirst.map { it.requiredCreatedById() }.toSet()
    val creatorNamesById = userQualifier.getCreatorFullNames(creatorIds)
    return rowsNewestFirst.map { it.toEntry(creatorNamesById) }
  }

  // The draft a session's first save created, found even when the session store lost that save.
  @TransactionalOnLocationSchema(readOnly = true)
  fun draftPurchaseIdOfSession(sessionId: UUID): UUID? =
    singlePurchaseIdOrNull(sessionId, PurchaseActivityAction.DRAFT_SAVED)

  @TransactionalOnLocationSchema(readOnly = true)
  fun orderedPurchaseIdOfSession(sessionId: UUID): UUID? =
    singlePurchaseIdOrNull(sessionId, PurchaseActivityAction.PURCHASE_ORDERED)

  private fun singlePurchaseIdOrNull(sessionId: UUID, action: PurchaseActivityAction): UUID? {
    val purchaseIds = purchaseActivityRepository.findSavedPurchaseIds(
      sessionId,
      action,
      PurchaseActivityOutcome.SUCCEEDED,
    )
    if (purchaseIds.size > 1) {
      throw PurchaseFailure(
        PurchaseFailureCode.Purchase.AMBIGUOUS_RECOVERY,
        "This unsaved purchase matches more than one saved purchase. " +
          "Refresh the Purchases list and open it from there.",
      )
    }
    return purchaseIds.singleOrNull()
  }

  private fun PurchaseActivityEntity.toEntry(creatorNamesById: Map<UUID, String>): PurchaseActivityEntry {
    val createdById = requiredCreatedById()
    return PurchaseActivityEntry(
      id = requiredId(),
      action = action,
      outcome = outcome,
      failureCode = failureCode,
      failureMessage = failureMessage,
      details = details,
      createdOn = requiredCreatedOn(),
      createdById = createdById,
      createdByName = creatorNamesById.getValue(createdById),
    )
  }

  companion object {
    const val DEFAULT_LIMIT = 200
    const val MAXIMUM_LIMIT = 500
  }
}
