package app.myliberty.easy_records.configuration.filters

import jakarta.servlet.http.HttpServletRequest
import app.myliberty.easy_records.configuration.datasource.DataSourceBeanNames
import app.myliberty.easy_records.configuration.security.TenantHeaders.LOCATION_ID_HEADER
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.core.location_user.api.LocationUserService
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.stereotype.Component
import org.springframework.transaction.support.DefaultTransactionDefinition
import java.util.UUID

@Component
class LocationSchemaInitializer(
    private val locationService: LocationService,
    private val locationUserService: LocationUserService,
    @param:Qualifier(DataSourceBeanNames.ORGANIZATION_SCHEMA_TRANSACTION_MANAGER)
    private val organizationTransactionManager: JpaTransactionManager
) {
    fun initialize(httpServletRequest: HttpServletRequest): Boolean {
        if (SessionContextProvider.getSession().organization == null) return true
        val organizationStatus = organizationTransactionManager.getTransaction(DefaultTransactionDefinition())
        try {
            return doInitialize(httpServletRequest)
        } finally {
            organizationTransactionManager.commit(organizationStatus)
        }
    }

    private fun doInitialize(httpServletRequest: HttpServletRequest): Boolean {
        val locationHeaderValue = httpServletRequest.getHeader(LOCATION_ID_HEADER)
        if (!StringUtils.hasValue(locationHeaderValue)) {
            return true
        }
        val locationId = UUID.fromString(locationHeaderValue)
        val location = locationService.getAllLocationDtos().find { it.id == locationId }
            ?: return false
        SessionContextProvider.initLocation(location)
        val userId = authenticatedUserId() ?: return false
        return locationUserService.isActiveLocationMember(userId)
    }
}
