package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityEntity
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Service
class SaleActivityRecorder(
    private val saleActivityRepository: SaleActivityRepository,
) {

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun recordSucceeded(
        saleActivityContext: SaleActivityContext,
        saleActivityAction: SaleActivityAction,
        details: Map<SaleActivityDetail, Any?>? = null,
    ) {
        recordSucceededAll(listOf(SucceededSaleActivity(saleActivityContext, saleActivityAction, details)))
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun recordSucceededAll(succeededSaleActivities: List<SucceededSaleActivity>) {
        val entities = succeededSaleActivities.flatMap { succeededSaleActivity ->
            saleIdsOrNull(succeededSaleActivity.context.saleIds).map { saleId ->
                SaleActivityEntity(
                    saleId = saleId,
                    sessionId = succeededSaleActivity.context.sessionId,
                    sessionRef = succeededSaleActivity.context.sessionRef,
                    action = succeededSaleActivity.action,
                    outcome = SaleActivityOutcome.SUCCEEDED,
                    failureCode = null,
                    failureMessage = null,
                    details = storedDetails(succeededSaleActivity.details),
                )
            }
        }
        if (entities.isNotEmpty()) saleActivityRepository.saveAll(entities)
    }

    @TransactionalOnLocationSchema(propagation = Propagation.REQUIRES_NEW)
    fun recordFailed(
        saleActivityContext: SaleActivityContext,
        saleActivityAction: SaleActivityAction,
        saleFailureCode: SaleFailureCode,
        failureMessage: String,
        involvedSaleIds: Set<UUID> = emptySet(),
    ) {
        saveFailed(saleActivityContext, saleActivityAction, saleFailureCode, failureMessage, involvedSaleIds)
    }

    // The caller's transaction may already be rolling back, so the ref is allocated in this one.
    @TransactionalOnLocationSchema(propagation = Propagation.REQUIRES_NEW)
    fun recordFailedInNewSession(
        saleActivityAction: SaleActivityAction,
        saleFailureCode: SaleFailureCode,
        failureMessage: String,
        involvedSaleIds: Set<UUID>,
    ) {
        val newSessionContext = SaleActivityContext(
            sessionId = UUID.randomUUID(),
            sessionRef = saleActivityRepository.nextSessionRef(),
            saleIds = emptySet(),
        )
        saveFailed(
            saleActivityContext = newSessionContext,
            saleActivityAction = saleActivityAction,
            saleFailureCode = saleFailureCode,
            failureMessage = failureMessage,
            involvedSaleIds = involvedSaleIds,
        )
    }

    private fun saveFailed(
        saleActivityContext: SaleActivityContext,
        saleActivityAction: SaleActivityAction,
        saleFailureCode: SaleFailureCode,
        failureMessage: String,
        involvedSaleIds: Set<UUID>,
    ) {
        val saleIds = saleActivityContext.saleIds + involvedSaleIds
        saleActivityRepository.saveAll(
            saleIdsOrNull(saleIds).map { saleId ->
                SaleActivityEntity(
                    saleId = saleId,
                    sessionId = saleActivityContext.sessionId,
                    sessionRef = saleActivityContext.sessionRef,
                    action = saleActivityAction,
                    outcome = SaleActivityOutcome.FAILED,
                    failureCode = saleFailureCode.code,
                    failureMessage = failureMessage,
                    details = null,
                )
            }
        )
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun recordOutsideSession(
        saleId: UUID,
        saleActivityAction: SaleActivityAction,
        details: Map<SaleActivityDetail, Any?>? = null,
    ) {
        recordSucceeded(
            saleActivityContext = SaleActivityContext(
                sessionId = UUID.randomUUID(),
                sessionRef = saleActivityRepository.nextSessionRef(),
                saleIds = setOf(saleId),
            ),
            saleActivityAction = saleActivityAction,
            details = details,
        )
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun attachSaleToSession(sessionId: UUID, saleId: UUID) {
        saleActivityRepository.attachSaleToSessionRows(saleId, sessionId)
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun allocateSessionRef(): Long = saleActivityRepository.nextSessionRef()

    private fun storedDetails(details: Map<SaleActivityDetail, Any?>?): Map<String, Any?>? =
        details?.mapKeys { (saleActivityDetail, _) -> saleActivityDetail.key }

    private fun saleIdsOrNull(saleIds: Set<UUID>): List<UUID?> =
        if (saleIds.isEmpty()) listOf(null) else saleIds.sortedBy { it.toString() }
}
