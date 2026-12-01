package app.myliberty.easy_records.configuration.session

import app.myliberty.easy_records.configuration.security.TenantHeaders
import app.myliberty.easy_records.organizations.business.core.location.api.LocationCapability
import app.myliberty.easy_records.organizations.business.core.location.api.LocationDto
import app.myliberty.easy_records.platform.business.organization.api.OrganizationBusinessType
import app.myliberty.easy_records.platform.business.organization.api.OrganizationDto
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.TenantMissingHeaderException
import java.util.UUID

object SessionContextProvider {
    const val ORGANIZATION_HAS_NO_BUSINESS_TYPE = "This organization has no business type"

    private val sessionContextThreadLocal = ThreadLocal<SessionContext?>()

    fun setSession(sessionContext: SessionContext) {
        sessionContextThreadLocal.set(sessionContext)
    }

    fun getSession(): SessionContext {
        return sessionContextThreadLocal.get() ?: SessionContext().also { sessionContextThreadLocal.set(it) }
    }

    fun getUserId(): UUID {
        return getSession().systemUserId ?: throw LibertyGenericException("User ID not found in session")
    }

    fun getUserIdOrNull(): UUID? {
        return getSession().systemUserId
    }

    fun getOrganizationId(): UUID {
        return getSession().organization?.id ?: throw TenantMissingHeaderException(TenantHeaders.ORGANIZATION_ID_HEADER)
    }

    fun getOrganizationIdOrNull(): UUID? {
        return getSession().organization?.id
    }

    fun getLocationId(): UUID {
        return getSession().location?.id ?: throw TenantMissingHeaderException(TenantHeaders.LOCATION_ID_HEADER)
    }

    fun getLocationIdOrNull(): UUID? {
        return getSession().location?.id
    }

    fun locationSupports(locationCapability: LocationCapability): Boolean =
        locationCapability in requireLocationSession().capabilities

    fun organizationRuns(businessType: OrganizationBusinessType): Boolean =
        getOrganizationBusinessType() == businessType

    fun getOrganizationBusinessTypeOrNull(): OrganizationBusinessType? = getSession().organization?.businessType

    fun getOrganizationBusinessType(): OrganizationBusinessType {
        val organization = getSession().organization
            ?: throw TenantMissingHeaderException(TenantHeaders.ORGANIZATION_ID_HEADER)
        return organization.businessType ?: throw LibertyGenericException(ORGANIZATION_HAS_NO_BUSINESS_TYPE)
    }

    private fun requireLocationSession(): LocationSession =
        getSession().location ?: throw TenantMissingHeaderException(TenantHeaders.LOCATION_ID_HEADER)

    fun getLocationSchema(): String {
        return getSession().location?.schemaName ?: throw LibertyGenericException("Location schema not found in session.")
    }

    fun getOrganizationSchema(): String {
        return getSession().organization?.schemaName ?: throw LibertyGenericException("Organization schema not found in session.")
    }

    fun getOrgTimezone(): String {
        return getSession().organization?.timezone ?: throw LibertyGenericException("Organization timezone not found in session.")
    }

    fun clear() {
        sessionContextThreadLocal.remove()
    }

    fun initOrganization(organization: OrganizationDto) {
        getSession().organization = OrgSession(
            id = organization.id,
            schemaName = organization.schemaName!!,
            timezone = organization.timezone,
            businessType = organization.businessType
        )
    }

    fun initLocation(location: LocationDto) {
        getSession().location = LocationSession(
            id = location.id,
            schemaName = location.schemaName!!,
            timezone = location.timezone,
            capabilities = location.locationType.capabilities,
        )
    }

    fun initSystemUser(userId: UUID) {
        getSession().systemUserId = userId
    }
}
