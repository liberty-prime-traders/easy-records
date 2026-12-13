package app.myliberty.easy_records.organizations.business.core.organization_admin.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.organization_admin.OrganizationAdminCache
import app.myliberty.easy_records.organizations.business.core.organization_admin.OrganizationAdminMapper
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@TransactionalOnOrganizationSchema(readOnly = true)
class OrganizationAdminDataFetcher(
    private val organizationAdminCache: OrganizationAdminCache,
    private val organizationAdminMapper: OrganizationAdminMapper,
) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAdminHistory(): Collection<OrganizationAdminResponseDto> {
        return organizationAdminCache.getAdminHistory()
            .map { organizationAdminMapper.toResponseDto(it) }
    }

    fun isActiveOrganizationAdmin(userId: UUID): Boolean =
        organizationAdminCache.getAdminHistory()
            .any { it.isActive() && it.userId == userId }

    fun isCurrentUserActiveOrganizationAdmin(): Boolean =
        isActiveOrganizationAdmin(SessionContextProvider.getUserId())
}
