package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedException
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.util.annotations.RequiresModule
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor

@Component
class ModuleGateInterceptor(private val moduleResolver: ModuleResolver) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (handler !is HandlerMethod) return true

        listOfNotNull(
            handler.beanType.getAnnotation(RequiresModule::class.java),
            handler.getMethodAnnotation(RequiresModule::class.java),
        ).forEach { gate ->
            val missingRequired = gate.allOf.filterNot { moduleResolver.holds(it) }
            if (missingRequired.isNotEmpty()) throw ModuleNotGrantedException(missingRequired)
            val noneOfAnyOfHeld = gate.anyOf.isNotEmpty() && gate.anyOf.none { moduleResolver.holds(it) }
            if (noneOfAnyOfHeld) throw ModuleNotGrantedException(gate.anyOf.toList())
        }
        return true
    }
}
