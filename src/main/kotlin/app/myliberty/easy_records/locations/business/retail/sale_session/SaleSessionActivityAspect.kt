package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionFailureRecorder
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.stereotype.Component
import java.util.UUID

@Aspect
@Component
class SaleSessionActivityAspect(
    private val saleSessionFailureRecorder: SaleSessionFailureRecorder,
    private val saleSessionLock: SaleSessionLock,
) {

    @Around("@annotation(app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity)")
    fun recordFailureOf(joinPoint: ProceedingJoinPoint): Any? {
        val methodSignature = joinPoint.signature as MethodSignature
        val recordsSaleActivity = methodSignature.method.getAnnotation(RecordsSaleActivity::class.java)
        val sessionId = joinPoint.args.firstOrNull { it is UUID } as? UUID?
            ?: return joinPoint.proceed()
        try {
            return saleSessionLock.withLock(sessionId) { joinPoint.proceed() }
        } catch (exception: SaleFailure) {
            saleSessionFailureRecorder.record(
                sessionId,
                recordsSaleActivity.defaultAction,
                exception.action,
                exception.code,
                exception.message,
                exception.saleIds,
            )
            throw exception
        } catch (exception: AuthorizationDeniedException) {
            throw exception
        } catch (exception: Throwable) {
            saleSessionFailureRecorder.record(
                sessionId,
                recordsSaleActivity.defaultAction,
                null,
                SaleFailureCode.Unexpected.UNEXPECTED,
                exception.message ?: exception.javaClass.simpleName,
                emptySet(),
            )
            throw exception
        }
    }
}
