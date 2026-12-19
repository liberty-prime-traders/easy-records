package app.myliberty.easy_records.configuration.filters

import jakarta.servlet.http.HttpServletRequest
import app.myliberty.easy_records.configuration.datasource.DataSourceBeanNames
import app.myliberty.easy_records.configuration.security.TenantHeaders.ORGANIZATION_ID_HEADER
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.organization_user.api.OrganizationUserService
import app.myliberty.easy_records.platform.business.organization.api.OrganizationService
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.stereotype.Component
import org.springframework.transaction.support.DefaultTransactionDefinition
import java.util.UUID

@Component
class OrganizationSchemaInitializer(
    private val organizationService: OrganizationService,
    private val organizationUserService: OrganizationUserService,
    @param:Qualifier(DataSourceBeanNames.PLATFORM_SCHEMA_TRANSACTION_MANAGER)
    private val platformTransactionManager: JpaTransactionManager
) {

    fun initialize(httpServletRequest: HttpServletRequest): Boolean {
        val platformStatus = platformTransactionManager.getTransaction(DefaultTransactionDefinition())
        try {
            return doInitialize(httpServletRequest)
        } finally {
            platformTransactionManager.commit(platformStatus)
        }
    }

    private fun doInitialize(httpServletRequest: HttpServletRequest): Boolean {
        val organizationHeaderValue = httpServletRequest.getHeader(ORGANIZATION_ID_HEADER)
        if (!StringUtils.hasValue(organizationHeaderValue)) {
            return true
        }
        val organizationId = UUID.fromString(organizationHeaderValue)
        val organization = organizationService.getAllOrganizationDtos().find { it.id == organizationId }
            ?: return false
        SessionContextProvider.initOrganization(organization)
        val userId = authenticatedUserId() ?: return false
        return organizationUserService.isActiveOrganizationMember(userId)
    }
}
