package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.RecordsPurchaseActivity
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.PurchaseSessionFailureRecorder
import app.myliberty.easy_records.util.exceptions.ApiError
import app.myliberty.easy_records.util.exceptions.GlobalExceptionHandler
import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerMapping
import java.util.UUID

@RestControllerAdvice(assignableTypes = [PurchaseSessionEndpoint::class])
@Order(Ordered.HIGHEST_PRECEDENCE)
class PurchaseSessionUnreadableRequestAdvice(
  private val purchaseSessionFailureRecorder: PurchaseSessionFailureRecorder,
  private val globalExceptionHandler: GlobalExceptionHandler,
) {

  @ExceptionHandler(HttpMessageNotReadableException::class)
  fun handleUnreadableBody(
    httpMessageNotReadableException: HttpMessageNotReadableException,
    handlerMethod: HandlerMethod,
    httpServletRequest: HttpServletRequest,
  ): ResponseEntity<ApiError> {
    val recordsPurchaseActivity = handlerMethod.getMethodAnnotation(RecordsPurchaseActivity::class.java)
    val sessionId = sessionIdOf(httpServletRequest)
    if (recordsPurchaseActivity != null && sessionId != null) {
      purchaseSessionFailureRecorder.recordUnreadableRequest(
        sessionId,
        recordsPurchaseActivity.defaultAction,
        httpMessageNotReadableException,
      )
    }
    return globalExceptionHandler.handleUnreadableBody(httpMessageNotReadableException, httpServletRequest)
  }

  private fun sessionIdOf(httpServletRequest: HttpServletRequest): UUID? {
    val pathVariables =
      httpServletRequest.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) as? Map<*, *>
    val sessionIdText = pathVariables?.get(SESSION_ID_PATH_VARIABLE) as? String ?: return null
    return runCatching { UUID.fromString(sessionIdText) }.getOrNull()
  }

  private companion object {
    const val SESSION_ID_PATH_VARIABLE = "sessionId"
  }
}
