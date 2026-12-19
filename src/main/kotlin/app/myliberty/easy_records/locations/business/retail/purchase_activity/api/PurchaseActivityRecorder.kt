package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityEntity
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Service
class PurchaseActivityRecorder(
    private val purchaseActivityRepository: PurchaseActivityRepository,
) {

    @TransactionalOnLocationSchema
    fun allocateSessionRef(): Long = purchaseActivityRepository.nextSessionRef()

    @TransactionalOnLocationSchema
    fun recordSucceeded(
        context: PurchaseActivityContext,
        action: PurchaseActivityAction,
        details: Map<String, Any?>? = null,
    ) {
        purchaseActivityRepository.save(
            PurchaseActivityEntity(
                purchaseId = context.purchaseId,
                sessionId = context.sessionId,
                sessionRef = context.sessionRef,
                action = action,
                outcome = PurchaseActivityOutcome.SUCCEEDED,
                failureCode = null,
                failureMessage = null,
                details = details,
            )
        )
    }

    @TransactionalOnLocationSchema(propagation = Propagation.REQUIRES_NEW)
    fun recordFailed(
        context: PurchaseActivityContext,
        action: PurchaseActivityAction,
        failureCode: String,
        failureMessage: String,
    ) {
        purchaseActivityRepository.save(
            PurchaseActivityEntity(
                purchaseId = context.purchaseId,
                sessionId = context.sessionId,
                sessionRef = context.sessionRef,
                action = action,
                outcome = PurchaseActivityOutcome.FAILED,
                failureCode = failureCode,
                failureMessage = failureMessage,
                details = null,
            )
        )
    }

    @TransactionalOnLocationSchema
    fun attachPurchaseToSession(sessionId: UUID, purchaseId: UUID) {
        purchaseActivityRepository.attachPurchaseToSessionRows(purchaseId, sessionId)
    }
}
