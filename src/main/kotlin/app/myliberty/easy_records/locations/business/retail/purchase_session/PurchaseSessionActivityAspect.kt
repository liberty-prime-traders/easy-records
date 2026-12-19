package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.RecordsPurchaseActivity
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.aspectj.lang.reflect.MethodSignature
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.stereotype.Component
import java.util.UUID

@Aspect
@Component
class PurchaseSessionActivityAspect(
  private val purchaseSessionFailureRecorder: PurchaseSessionFailureRecorder,
) {

  @Around("@annotation(app.myliberty.easy_records.locations.business.retail.purchase_activity.api.RecordsPurchaseActivity)")
  fun recordFailureOf(joinPoint: ProceedingJoinPoint): Any? {
    val methodSignature = joinPoint.signature as MethodSignature
    val recordsPurchaseActivity = methodSignature.method.getAnnotation(RecordsPurchaseActivity::class.java)
    val sessionId = joinPoint.args.firstOrNull { it is UUID } as? UUID
      ?: return joinPoint.proceed()
    try {
      return joinPoint.proceed()
    } catch (exception: AuthorizationDeniedException) {
      throw exception
    } catch (exception: Throwable) {
      purchaseSessionFailureRecorder.record(
        sessionId = sessionId,
        defaultAction = recordsPurchaseActivity.defaultAction,
        failureMessage = exception.message ?: exception.javaClass.simpleName,
      )
      throw exception
    }
  }
}
