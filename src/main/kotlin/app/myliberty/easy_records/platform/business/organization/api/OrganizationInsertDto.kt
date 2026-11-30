package app.myliberty.easy_records.platform.business.organization.api

import java.io.Serializable
import java.util.UUID
import app.myliberty.easy_records.platform.business.organization.OrganizationBusinessType

data class OrganizationInsertDto(
    val name: String,
    val subdomain: String,
    val passCode: UUID,
    val description: String? = null,
    val hidden: Boolean = false,
    val timezone: String = "Africa/Addis_Ababa",
    val businessType: OrganizationBusinessType = OrganizationBusinessType.RETAIL
) : Serializable
