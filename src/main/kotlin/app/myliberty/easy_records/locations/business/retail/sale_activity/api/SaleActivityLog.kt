package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityDetailsResolver
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityEntity
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityLabels
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class SaleActivityLog(
    private val saleActivityRepository: SaleActivityRepository,
    private val saleActivityDetailsResolver: SaleActivityDetailsResolver,
) {

    @TransactionalOnLocationSchema(readOnly = true)
    fun entriesFor(sessionId: UUID, saleId: UUID?): List<SaleActivityEntry> {
        val sessionRows = saleActivityRepository.findBySessionId(sessionId)
            .filter { saleActivityEntity -> belongsToSale(saleActivityEntity, saleId) }
        val saleRows = saleId?.let { saleActivityRepository.findBySaleId(it) }.orEmpty()
        val saleActivityLabels = saleActivityDetailsResolver.loadLabels()
        return (sessionRows + saleRows)
            .distinctBy { it.id }
            .sortedWith(NEWEST_FIRST)
            .map { it.toEntry(saleActivityLabels) }
    }

    // The sale a session's first draft save created, found even when the session store lost that save.
    @TransactionalOnLocationSchema(readOnly = true)
    fun draftSaleIdOfSession(sessionId: UUID): UUID? =
        saleActivityRepository.findSavedSaleIds(sessionId, SaleActivityAction.DRAFT_SAVED, SaleActivityOutcome.SUCCEEDED)
            .singleOrNull()

    private fun SaleActivityEntity.toEntry(saleActivityLabels: SaleActivityLabels) = SaleActivityEntry(
        id = requiredId(),
        action = action,
        outcome = outcome,
        failureCode = failureCode,
        failureMessage = failureMessage,
        details = saleActivityDetailsResolver.resolve(action, details, saleActivityLabels),
        createdOn = requiredCreatedOn(),
        createdById = requiredCreatedById(),
        createdByName = saleActivityLabels.userNamesById.getValue(requiredCreatedById()),
    )

    // A consolidation writes its source sales' rows under the new sale's session; those stay on the source sales.
    private fun belongsToSale(saleActivityEntity: SaleActivityEntity, saleId: UUID?): Boolean =
        saleId == null || saleActivityEntity.saleId == null || saleActivityEntity.saleId == saleId

    private companion object {
        val NEWEST_FIRST: Comparator<SaleActivityEntity> =
            compareByDescending<SaleActivityEntity> { it.createdOn }.thenByDescending { it.referenceNumber }
    }
}
