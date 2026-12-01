package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.util.annotations.RequiresLocationCapability
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor

/**
 * Two gates. The organization's business type is matched against the endpoint's package, so a new endpoint under
 * `<tier>.rest.endpoints.<product>` is gated without anyone remembering to annotate it. A capability of the
 * location inside that product is declared with [RequiresLocationCapability].
 */
@Component
class EndpointAccessInterceptor : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (handler !is HandlerMethod) return true

        val businessType = EndpointBusinessTypes.of(handler.beanType.packageName)
        if (businessType != null && !SessionContextProvider.organizationRuns(businessType)) {
            throw LibertyGenericException(String.format(NOT_AVAILABLE_FOR_ORGANIZATION, businessType.label))
        }

        val locationCapability = handler.getMethodAnnotation(RequiresLocationCapability::class.java)?.value
            ?: handler.beanType.getAnnotation(RequiresLocationCapability::class.java)?.value
        if (locationCapability != null && !SessionContextProvider.locationSupports(locationCapability)) {
            throw LibertyGenericException(String.format(NOT_AVAILABLE_AT_LOCATION, locationCapability.label))
        }

        return true
    }

    companion object {
        const val NOT_AVAILABLE_AT_LOCATION = "%s is not available at this location"
        const val NOT_AVAILABLE_FOR_ORGANIZATION = "%s is not available for this organization"
    }
}
