package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionFailureRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.reflect.MethodSignature
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.security.authorization.AuthorizationDeniedException
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionActivityAspectTest {

    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val passThroughSaleSessionLock = object : SaleSessionLock {
        override fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT = action()
    }
    private val saleSessionActivityAspect = SaleSessionActivityAspect(
        SaleSessionFailureRecorder(saleSessionStore, saleActivityRecorder),
        passThroughSaleSessionLock,
    )
    private val removeLineMethod = FakeSessionEndpoint::class.java.getMethod("removeLine", UUID::class.java)

    @Test
    fun `a sale failure records the action it carries instead of the endpoint default`() {
        val sessionId = UUID.randomUUID()
        val saleId = UUID.randomUUID()
        givenSessionLoads(sessionId, sessionWithRef(sessionId, saleId = saleId))
        val failure = SaleFailure(
            code = SaleFailureCode.Sale.ALREADY_VOIDED,
            message = "Sale is already voided",
            saleIds = setOf(saleId),
            action = SaleActivityAction.SALE_VOIDED,
        )

        val thrown = assertThrows(SaleFailure::class.java) { proceedThrowing(sessionId, failure) }

        assertSame(failure, thrown)
        verify(saleActivityRecorder).recordFailed(
            activityContext(sessionId, setOf(saleId)),
            SaleActivityAction.SALE_VOIDED,
            SaleFailureCode.Sale.ALREADY_VOIDED,
            "Sale is already voided",
            setOf(saleId),
        )
    }

    @Test
    fun `a sale failure without its own action records the endpoint default action`() {
        val sessionId = UUID.randomUUID()
        givenSessionLoads(sessionId, sessionWithRef(sessionId))
        val failure = SaleFailure(SaleFailureCode.Line.LINE_NOT_FOUND, "Quantity must be positive")

        assertThrows(SaleFailure::class.java) { proceedThrowing(sessionId, failure) }

        verify(saleActivityRecorder).recordFailed(
            activityContext(sessionId, emptySet()),
            SaleActivityAction.LINE_REMOVED,
            SaleFailureCode.Line.LINE_NOT_FOUND,
            "Quantity must be positive",
            emptySet(),
        )
    }

    @Test
    fun `an exception that is not a sale failure records an unexpected failure and is rethrown`() {
        val sessionId = UUID.randomUUID()
        givenSessionLoads(sessionId, sessionWithRef(sessionId))
        val exception = IllegalStateException("database went away")

        val thrown = assertThrows(IllegalStateException::class.java) { proceedThrowing(sessionId, exception) }

        assertSame(exception, thrown)
        verify(saleActivityRecorder).recordFailed(
            activityContext(sessionId, emptySet()),
            SaleActivityAction.LINE_REMOVED,
            SaleFailureCode.Unexpected.UNEXPECTED,
            "database went away",
            emptySet(),
        )
    }

    @Test
    fun `a failure of a session that cannot be loaded is not recorded`() {
        val sessionId = UUID.randomUUID()
        `when`(saleSessionStore.loadOrNull(sessionId)).thenReturn(null)

        assertThrows(SaleFailure::class.java) {
            proceedThrowing(sessionId, SaleFailure(SaleFailureCode.Line.LINE_NOT_FOUND, "Quantity must be positive"))
        }

        verifyNoInteractions(saleActivityRecorder)
    }

    @Test
    fun `a failure of a session without a session ref is not recorded`() {
        val sessionId = UUID.randomUUID()
        givenSessionLoads(sessionId, sessionWithRef(sessionId, sessionRef = null))

        assertThrows(SaleFailure::class.java) {
            proceedThrowing(sessionId, SaleFailure(SaleFailureCode.Line.LINE_NOT_FOUND, "Quantity must be positive"))
        }

        verifyNoInteractions(saleActivityRecorder)
    }

    @Test
    fun `a denied authorization is rethrown without recording a sale failure`() {
        val sessionId = UUID.randomUUID()
        givenSessionLoads(sessionId, sessionWithRef(sessionId))
        val denial = AuthorizationDeniedException("Access Denied")

        val thrown = assertThrows(AuthorizationDeniedException::class.java) { proceedThrowing(sessionId, denial) }

        assertSame(denial, thrown)
        verifyNoInteractions(saleActivityRecorder)
    }

    @Test
    fun `a call that succeeds returns its result and records nothing`() {
        val sessionId = UUID.randomUUID()
        val joinPoint = joinPointWithArguments(sessionId)
        `when`(joinPoint.proceed()).thenReturn("saved")

        val result = saleSessionActivityAspect.recordFailureOf(joinPoint)

        assertEquals("saved", result)
        verifyNoInteractions(saleSessionStore, saleActivityRecorder)
    }

    @Test
    fun `a call with no session id argument proceeds without looking up a session`() {
        val joinPoint = mock(ProceedingJoinPoint::class.java)
        val signature = mock(MethodSignature::class.java)
        `when`(signature.method).thenReturn(removeLineMethod)
        `when`(joinPoint.signature).thenReturn(signature)
        `when`(joinPoint.args).thenReturn(arrayOf<Any?>("not a session id"))
        `when`(joinPoint.proceed()).thenReturn(null)

        saleSessionActivityAspect.recordFailureOf(joinPoint)

        verifyNoInteractions(saleSessionStore, saleActivityRecorder)
    }

    private fun givenSessionLoads(sessionId: UUID, session: SaleSession) {
        `when`(saleSessionStore.loadOrNull(sessionId)).thenReturn(session)
    }

    private fun proceedThrowing(sessionId: UUID, throwable: Throwable) {
        val joinPoint = joinPointWithArguments(sessionId)
        `when`(joinPoint.proceed()).thenThrow(throwable)
        saleSessionActivityAspect.recordFailureOf(joinPoint)
    }

    private fun joinPointWithArguments(sessionId: UUID): ProceedingJoinPoint {
        val joinPoint = mock(ProceedingJoinPoint::class.java)
        val signature = mock(MethodSignature::class.java)
        `when`(signature.method).thenReturn(removeLineMethod)
        `when`(joinPoint.signature).thenReturn(signature)
        `when`(joinPoint.args).thenReturn(arrayOf<Any?>(sessionId))
        return joinPoint
    }

    private fun sessionWithRef(sessionId: UUID, saleId: UUID? = null, sessionRef: Long? = 7L): SaleSession {
        val builtSession = SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
        return builtSession.copy(saleId = saleId, sessionRef = sessionRef)
    }

    private fun activityContext(sessionId: UUID, saleIds: Set<UUID>) =
        SaleActivityContext(sessionId = sessionId, sessionRef = 7L, saleIds = saleIds)

    private class FakeSessionEndpoint {
        @RecordsSaleActivity(SaleActivityAction.LINE_REMOVED)
        fun removeLine(sessionId: UUID) = Unit
    }
}
