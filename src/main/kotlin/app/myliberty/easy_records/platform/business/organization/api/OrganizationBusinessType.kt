package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.util.enums.HasCode

/** `endpointPackages` are the endpoint packages only an organization of this business type may call. */
enum class OrganizationBusinessType(
    override val code: String,
    val label: String,
    val module: Module,
    val endpointPackages: Set<String>,
) : HasCode {
    RETAIL(
        "RETL", "Retail", Module.RETAIL,
        setOf(
            "app.myliberty.easy_records.locations.rest.endpoints.retail",
            "app.myliberty.easy_records.organizations.rest.endpoints.retail",
        )
    ),
    RENTAL(
        "RNTL", "Rental", Module.RENTAL,
        setOf(
            "app.myliberty.easy_records.locations.rest.endpoints.rental",
            "app.myliberty.easy_records.organizations.rest.endpoints.rental",
        )
    )
}
