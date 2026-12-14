package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader

@WithDefaultLocationSession
class SaleSessionFailureRecorderTest {

    private val sessionId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val saleSessionFailureRecorder = SaleSessionFailureRecorder(saleSessionStore, saleActivityRecorder)

    @Test
    fun `a body rejected by a business rule is recorded under the endpoint action with the rule's message`() {
        givenSessionLoads()
        val unreadableRequest = RuntimeException(
            "JSON parse error",
            LibertyGenericException("Quantity must not be negative"),
        )

        saleSessionFailureRecorder.recordUnreadableRequest(
            sessionId,
            SaleActivityAction.LINE_QUANTITY_CHANGED,
            unreadableRequest,
        )

        verify(saleActivityRecorder).recordFailed(
            activityContext(),
            SaleActivityAction.LINE_QUANTITY_CHANGED,
            SaleFailureCode.Request.INVALID_BODY,
            "Quantity must not be negative",
            emptySet(),
        )
    }

    @Test
    fun `a sale failure inside an unreadable body keeps its own code and action`() {
        givenSessionLoads()
        val saleFailure = SaleFailure(
            code = SaleFailureCode.Payment.VOID_REASON_REQUIRED,
            message = "voidReason is required",
            action = SaleActivityAction.PAYMENT_VOIDED,
        )

        saleSessionFailureRecorder.recordUnreadableRequest(
            sessionId,
            SaleActivityAction.PAYMENT_REMOVED,
            RuntimeException("JSON parse error", saleFailure),
        )

        verify(saleActivityRecorder).recordFailed(
            activityContext(),
            SaleActivityAction.PAYMENT_VOIDED,
            SaleFailureCode.Payment.VOID_REASON_REQUIRED,
            "voidReason is required",
            emptySet(),
        )
    }

    @Test
    fun `a body that cannot be read at all is recorded with a generic message`() {
        givenSessionLoads()

        saleSessionFailureRecorder.recordUnreadableRequest(
            sessionId,
            SaleActivityAction.PAYMENT_ADDED,
            RuntimeException("Unexpected character"),
        )

        verify(saleActivityRecorder).recordFailed(
            activityContext(),
            SaleActivityAction.PAYMENT_ADDED,
            SaleFailureCode.Request.INVALID_BODY,
            "The request body could not be read",
            emptySet(),
        )
    }

    @Test
    fun `a failure to record the failure never replaces the business error the caller is about to report`() {
        givenSessionLoads()
        doThrow(IllegalStateException("activity table unavailable"))
            .`when`(saleActivityRecorder)
            .recordFailed(activityContext(), SaleActivityAction.LINE_QUANTITY_CHANGED, SaleFailureCode.Sale.NO_LINES, "No lines", emptySet())

        saleSessionFailureRecorder.record(
            sessionId = sessionId,
            defaultAction = SaleActivityAction.LINE_QUANTITY_CHANGED,
            failureAction = null,
            saleFailureCode = SaleFailureCode.Sale.NO_LINES,
            failureMessage = "No lines",
            involvedSaleIds = emptySet(),
        )

        verify(saleActivityRecorder).recordFailed(
            activityContext(), SaleActivityAction.LINE_QUANTITY_CHANGED, SaleFailureCode.Sale.NO_LINES, "No lines", emptySet()
        )
    }

    private fun givenSessionLoads() {
        val saleSession = SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
            .copy(sessionRef = 7L)
        `when`(saleSessionStore.loadOrNull(sessionId)).thenReturn(saleSession)
    }

    private fun activityContext() = SaleActivityContext(sessionId = sessionId, sessionRef = 7L, saleIds = emptySet())
}
