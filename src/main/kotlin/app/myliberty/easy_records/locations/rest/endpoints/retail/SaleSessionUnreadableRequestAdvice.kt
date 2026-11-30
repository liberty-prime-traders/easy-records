package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.RecordsSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionFailureRecorder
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

@RestControllerAdvice(assignableTypes = [SaleSessionEndpoint::class])
@Order(Ordered.HIGHEST_PRECEDENCE)
class SaleSessionUnreadableRequestAdvice(
    private val saleSessionFailureRecorder: SaleSessionFailureRecorder,
    private val globalExceptionHandler: GlobalExceptionHandler,
) {

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadableBody(
        httpMessageNotReadableException: HttpMessageNotReadableException,
        handlerMethod: HandlerMethod,
        httpServletRequest: HttpServletRequest,
    ): ResponseEntity<ApiError> {
        val recordsSaleActivity = handlerMethod.getMethodAnnotation(RecordsSaleActivity::class.java)
        val sessionId = sessionIdOf(httpServletRequest)
        if (recordsSaleActivity != null && sessionId != null) {
            saleSessionFailureRecorder.recordUnreadableRequest(
                sessionId,
                recordsSaleActivity.defaultAction,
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
