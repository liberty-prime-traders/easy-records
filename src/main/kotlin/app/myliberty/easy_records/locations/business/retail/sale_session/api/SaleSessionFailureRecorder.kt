package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class SaleSessionFailureRecorder(
    private val saleSessionStore: SaleSessionStore,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    fun record(
        sessionId: UUID,
        defaultAction: SaleActivityAction,
        failureAction: SaleActivityAction?,
        saleFailureCode: SaleFailureCode,
        failureMessage: String?,
        involvedSaleIds: Set<UUID>,
    ) {
        try {
            val saleSession = saleSessionStore.loadOrNull(sessionId) ?: return
            val saleActivityContext = saleSession.activityContextOrNull() ?: return
            saleActivityRecorder.recordFailed(
                saleActivityContext = saleActivityContext,
                saleActivityAction = failureAction ?: defaultAction,
                saleFailureCode = saleFailureCode,
                failureMessage = failureMessage ?: saleFailureCode.code,
                involvedSaleIds = involvedSaleIds,
            )
        } catch (recordingException: Exception) {
            log.error("Could not record a failed sale activity for session $sessionId", recordingException)
        }
    }

    fun recordUnreadableRequest(sessionId: UUID, defaultAction: SaleActivityAction, unreadableRequest: Throwable) {
        val causeChain = generateSequence(unreadableRequest) { it.cause }.toList()
        val saleFailure = causeChain.filterIsInstance<SaleFailure>().firstOrNull()
        if (saleFailure != null) {
            record(
                sessionId = sessionId,
                defaultAction = defaultAction,
                failureAction = saleFailure.action,
                saleFailureCode = saleFailure.code,
                failureMessage = saleFailure.message,
                involvedSaleIds = saleFailure.saleIds,
            )
            return
        }
        val businessError = causeChain.filterIsInstance<LibertyGenericException>().firstOrNull()
        record(
            sessionId = sessionId,
            defaultAction = defaultAction,
            failureAction = null,
            saleFailureCode = SaleFailureCode.Request.INVALID_BODY,
            failureMessage = businessError?.message ?: UNREADABLE_BODY_MESSAGE,
            involvedSaleIds = emptySet(),
        )
    }

    private companion object {
        const val UNREADABLE_BODY_MESSAGE = "The request body could not be read"
    }
}
