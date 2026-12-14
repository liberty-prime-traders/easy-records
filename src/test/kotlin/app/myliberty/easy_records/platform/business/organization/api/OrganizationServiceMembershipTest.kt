package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.core.org_profile.api.OrgProfileService
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminDataFetcher
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminService
import app.myliberty.easy_records.organizations.business.core.organization_user.api.OrganizationUserService
import app.myliberty.easy_records.platform.business.authorization_pass.api.AuthorizationPassService
import app.myliberty.easy_records.platform.business.module.api.ModuleGrantService
import app.myliberty.easy_records.platform.business.organization.OrganizationCache
import app.myliberty.easy_records.platform.business.organization.OrganizationMapper
import app.myliberty.easy_records.platform.business.organization.OrganizationSchemaService
import app.myliberty.easy_records.platform.business.organization.OrganizationValidator
import app.myliberty.easy_records.platform.business.organization_join_request.api.OrganizationJoinRequestService
import app.myliberty.easy_records.platform.business.reserved_subdomain.api.ReservedSubdomainService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class OrganizationServiceMembershipTest {

    private val userId = UUID.randomUUID()
    private val originalOrganization = OrgSession(UUID.randomUUID(), "original", "UTC")
    private val firstOrganization = organization("first", "first-schema")
    private val secondOrganization = organization("second", "second-schema")
    private val organizationCache = mock(OrganizationCache::class.java)
    private val organizationMapper = mock(OrganizationMapper::class.java)
    private val organizationUserService = mock(OrganizationUserService::class.java)

    private val service = OrganizationService(
        organizationMapper,
        organizationCache,
        mock(LocationService::class.java),
        mock(ReservedSubdomainService::class.java),
        mock(OrganizationAdminService::class.java),
        mock(OrganizationAdminDataFetcher::class.java),
        mock(OrganizationValidator::class.java),
        mock(OrganizationJoinRequestService::class.java),
        mock(OrganizationSchemaService::class.java),
        organizationUserService,
        mock(AuthorizationPassService::class.java),
        mock(OrgProfileService::class.java),
        mock(ModuleGrantService::class.java)
    )

    @BeforeEach
    fun setSession() {
        SessionContextProvider.setSession(SessionContext(systemUserId = userId, organization = originalOrganization))
        `when`(organizationCache.getAllOrganizations()).thenReturn(listOf(firstOrganization, secondOrganization))
        `when`(organizationUserService.isActiveOrganizationMember(userId)).thenReturn(true, false)
        `when`(organizationMapper.toResponseDto(firstOrganization)).thenReturn(response(firstOrganization))
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `returns only memberships and restores the previous organization context`() {
        val result = service.getOrganizationsForCurrentUser()

        assertEquals(listOf(firstOrganization.id), result.map { it.id })
        assertEquals(originalOrganization, SessionContextProvider.getSession().organization)
    }

    private fun organization(schema: String, schemaName: String) = OrganizationDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = schema,
        name = schema,
        schemaName = schemaName
    )

    private fun response(organization: OrganizationDto) = OrganizationResponseDto(
        id = organization.id,
        createdBy = organization.createdById.toString(),
        createdOn = organization.createdOn,
        name = organization.name,
        description = organization.description,
        hidden = organization.hidden,
        currentDbVersion = null,
        creationPassReferenceNumber = null,
        subdomain = organization.subdomain,
        referenceNumber = organization.referenceNumber
    )
}
