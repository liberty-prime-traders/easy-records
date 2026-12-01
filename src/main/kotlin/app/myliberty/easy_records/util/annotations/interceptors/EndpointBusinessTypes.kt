package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType

object EndpointBusinessTypes {

    private const val ENDPOINT_PACKAGE_MARKER = ".rest.endpoints."
    val CORE_ENDPOINT_PACKAGES = setOf(
        "app.myliberty.easy_records.locations.rest.endpoints.core",
        "app.myliberty.easy_records.organizations.rest.endpoints.core",
    )

    /**
     * The business type an endpoint package belongs to, or null for core and for packages outside the endpoints.
     * An endpoints package that is neither core nor listed by a business type fails loudly, so a new product's
     * endpoints are never served ungated.
     */
    fun of(endpointPackageName: String): OrganizationBusinessType? {
        if (isWithin(endpointPackageName, CORE_ENDPOINT_PACKAGES)) return null
        OrganizationBusinessType.entries.find { isWithin(endpointPackageName, it.endpointPackages) }
            ?.let { return it }
        check(!endpointPackageName.contains(ENDPOINT_PACKAGE_MARKER)) {
            "Endpoint package $endpointPackageName is neither core nor listed by an OrganizationBusinessType"
        }
        return null
    }

    private fun isWithin(packageName: String, parentPackages: Set<String>): Boolean =
        parentPackages.any { packageName == it || packageName.startsWith("$it.") }
}
