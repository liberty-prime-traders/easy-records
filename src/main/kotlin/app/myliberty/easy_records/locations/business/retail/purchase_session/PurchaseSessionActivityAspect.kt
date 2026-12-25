package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.RecordsPurchaseActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.PurchaseSessionFailureRecorder
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.springframework.security.authorization.AuthorizationDeniedException
import org.springframework.stereotype.Component
import java.util.UUID

@Aspect
@Component
class PurchaseSessionActivityAspect(
  private val purchaseSessionFailureRecorder: PurchaseSessionFailureRecorder,
) {

  @Around("@annotation(recordsPurchaseActivity)")
  fun recordFailureOf(
    joinPoint: ProceedingJoinPoint,
    recordsPurchaseActivity: RecordsPurchaseActivity,
  ): Any? {
    val sessionId = joinPoint.args.firstOrNull { it is UUID } as? UUID
      ?: return joinPoint.proceed()
    try {
      return joinPoint.proceed()
    } catch (exception: AuthorizationDeniedException) {
      throw exception
    } catch (exception: PurchaseFailure) {
      purchaseSessionFailureRecorder.record(
        sessionId = sessionId,
        defaultAction = recordsPurchaseActivity.defaultAction,
        failureCode = exception.code,
        failureMessage = exception.message,
      )
      throw exception
    } catch (exception: LibertyGenericException) {
      purchaseSessionFailureRecorder.record(
        sessionId = sessionId,
        defaultAction = recordsPurchaseActivity.defaultAction,
        failureCode = PurchaseFailureCode.Request.REFUSED,
        failureMessage = exception.message,
      )
      throw exception
    } catch (exception: Throwable) {
      purchaseSessionFailureRecorder.record(
        sessionId = sessionId,
        defaultAction = recordsPurchaseActivity.defaultAction,
        failureCode = PurchaseFailureCode.Unexpected.UNEXPECTED,
        failureMessage = UNEXPECTED_FAILURE_MESSAGE,
      )
      throw exception
    }
  }

  private companion object {
    const val UNEXPECTED_FAILURE_MESSAGE = "Something went wrong. Try again."
  }
}
