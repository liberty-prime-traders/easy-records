package app.myliberty.easy_records.configuration.session

import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import java.util.UUID

data class OrgSession(
    val id: UUID,
    val schemaName: String,
    val timezone: String? = null,
    val businessType: OrganizationBusinessType? = null
)
