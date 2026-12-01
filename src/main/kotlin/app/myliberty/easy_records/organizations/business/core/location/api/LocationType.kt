package app.myliberty.easy_records.organizations.business.core.location.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import app.myliberty.easy_records.util.enums.HasCode

enum class LocationType(
    override val code: String,
    val businessType: OrganizationBusinessType,
    val capabilities: Set<LocationCapability>,
) : HasCode {
    SHOP("SHP", OrganizationBusinessType.RETAIL, setOf(LocationCapability.SELLING)),
    STORE("STR", OrganizationBusinessType.RETAIL, emptySet());

    /** Nothing when the organization does not run this type's business, so a capability never outlives its business. */
    fun modulesIn(organizationBusinessType: OrganizationBusinessType?): Set<Module> {
        if (organizationBusinessType != businessType) return emptySet()
        return setOf(businessType.module) + capabilities.map { it.module }
    }
}
