package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.organization_admin.OrganizationAdminCache
import app.myliberty.easy_records.organizations.business.core.organization_admin.OrganizationAdminRepository
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminInsertDto
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class OrganizationAdminSeeder(
  private val organizationAdminCache: OrganizationAdminCache,
  private val organizationAdminRepository: OrganizationAdminRepository,
) {

  // Needs the organization session. The table survives the reset, so a feature that adds or ends admin records
  // (@changes-organization-admins) calls this afterwards, and the initializer calls it once at startup.
  @TransactionalOnOrganizationSchema
  fun restoreFounderAsOnlyAdmin(founderUserId: UUID) {
    organizationAdminRepository.deleteAll()
    organizationAdminRepository.flush()
    organizationAdminCache.create(OrganizationAdminInsertDto(userId = founderUserId))
  }
}
