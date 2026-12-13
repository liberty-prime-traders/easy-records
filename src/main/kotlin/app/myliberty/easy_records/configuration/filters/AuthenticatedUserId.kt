package app.myliberty.easy_records.configuration.filters

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import java.util.UUID

internal fun authenticatedUserId(): UUID? {
    val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt ?: return null
    return UUID.fromString(jwt.subject)
}
