package app.myliberty.easy_records.platform.business.organization.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.core.location.api.LocationResponseDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.core.org_profile.api.OrgProfileService
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminDataFetcher
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminService
import app.myliberty.easy_records.organizations.business.core.organization_user.api.OrganizationUserService
import app.myliberty.easy_records.platform.business.authorization_pass.api.AuthorizationPassService
import app.myliberty.easy_records.platform.business.authorization_pass.api.PassType
import app.myliberty.easy_records.platform.business.module.api.ModuleGrantService
import app.myliberty.easy_records.platform.business.organization.OrganizationCache
import app.myliberty.easy_records.platform.business.organization.OrganizationMapper
import app.myliberty.easy_records.platform.business.organization.OrganizationSchemaService
import app.myliberty.easy_records.platform.business.organization.OrganizationValidator
import app.myliberty.easy_records.platform.business.organization_join_request.api.OrganizationJoinRequestService
import app.myliberty.easy_records.platform.business.organization_join_request.api.OrganizationLaunchResponseDto
import app.myliberty.easy_records.platform.business.reserved_subdomain.api.ReservedDomainStatus
import app.myliberty.easy_records.platform.business.reserved_subdomain.api.ReservedSubdomainService
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.SchemaNameGenerator
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.data.crossstore.ChangeSetPersister.NotFoundException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema
class OrganizationService(
    private val organizationMapper: OrganizationMapper,
    private val organizationCache: OrganizationCache,
    private val locationService: LocationService,
    private val reservedSubdomainService: ReservedSubdomainService,
    private val organizationAdminService: OrganizationAdminService,
    private val organizationAdminDataFetcher: OrganizationAdminDataFetcher,
    private val organizationValidator: OrganizationValidator,
    private val organizationJoinRequestService: OrganizationJoinRequestService,
    private val organizationSchemaService: OrganizationSchemaService,
    private val organizationUserService: OrganizationUserService,
    private val authorizationPassService: AuthorizationPassService,
    private val orgProfileService: OrgProfileService,
    private val moduleGrantService: ModuleGrantService,
) {

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAllOrganizations(): Collection<OrganizationResponseDto> =
        organizationCache.getAllOrganizations().map { organizationMapper.toResponseDto(it) }

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getOrganizationsForCurrentUser(): Collection<OrganizationResponseDto> {
        val userId = SessionContextProvider.getUserId()
        val previousOrganization = SessionContextProvider.getSession().organization
        return try {
            organizationCache.getAllOrganizations()
                .filter { organization ->
                    SessionContextProvider.initOrganization(organization)
                    organizationUserService.isActiveOrganizationMember(userId)
                }
                .map { organizationMapper.toResponseDto(it) }
        } finally {
            SessionContextProvider.getSession().organization = previousOrganization
        }
    }

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAllOrganizationDtos(): Collection<OrganizationDto> = organizationCache.getAllOrganizations()

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getBySchema(schema: String): OrganizationDto =
        organizationCache.getAllOrganizations().find { it.schemaName == schema }
            ?: throw LibertyGenericException("No organization found for schema $schema.")

    fun updateCurrentDbVersion(organizationId: UUID, versionId: UUID) {
        val org = organizationCache.getAllOrganizations().find { it.id == organizationId }
            ?: throw LibertyGenericException("Organization not found")
        organizationCache.save(org.copy(currentDbVersionId = versionId))
    }

    fun createOrganization(dto: OrganizationInsertDto): OrganizationResponseDto {
        val passId = authorizationPassService.redeem(dto.passCode, PassType.CREATE_ORGANIZATION)
        organizationValidator.validateNameOnSave(dto.name)
        DateTimes.validateTimezone(dto.timezone)
        markSubdomainAsUsed(dto.subdomain)
        val schemaName = createOrganizationSchema(dto.subdomain)
        try {
            val saved = organizationCache.create(dto, schemaName, passId)
            SessionContextProvider.initOrganization(saved)
            organizationAdminService.registerFounder(saved.createdById)
            organizationUserService.registerFounder(saved.createdById)
            moduleGrantService.applySignupTemplate(saved.id, dto.signupTemplate)
            orgProfileService.applySeedDefaults()
            return organizationMapper.toResponseDto(saved)
        } catch (e: Exception) {
            organizationSchemaService.dropSchema(schemaName)
            throw e
        }
    }

    private fun createOrganizationSchema(subdomain: String): String {
        val schemaName = SchemaNameGenerator.convertTrustedSubdomainToSchema(subdomain, "org")
        organizationSchemaService.createSchema(schemaName)
        return schemaName
    }

    private fun markSubdomainAsUsed(subdomain: String) {
        val reservedSubdomain = reservedSubdomainService.getReservedSubdomains()
            .find { it.subdomain == subdomain && it.status == ReservedDomainStatus.UNUSED }
            ?: throw LibertyGenericException("Subdomain '$subdomain' was not reserved")
        reservedSubdomainService.markSubdomainAsUsed(reservedSubdomain.id)
    }

    fun updateOrganization(dto: OrganizationUpdateDto): OrganizationResponseDto {
        val organizationId = SessionContextProvider.getOrganizationId()
        organizationValidator.validateNameOnSave(dto.name, organizationId)
        DateTimes.validateTimezone(dto.timezone)
        val existing = organizationCache.getAllOrganizations()
            .find { it.id == organizationId } ?: throw NotFoundException()
        val saved = organizationCache.save(dto.applyTo(existing))
        return organizationMapper.toResponseDto(saved)
    }

    fun deleteOrganization() {
        val organizationId = SessionContextProvider.getOrganizationId()
        organizationCache.getAllOrganizations().find { it.id == organizationId }?.apply {
            organizationCache.deleteOrganization(organizationId)
        }
    }

    fun attemptOrganizationLaunch(domain: String): OrganizationLaunchResponseDto {
        val userId = SessionContextProvider.getUserId()
        val organization = organizationCache.getOrganizationByDomain(domain)
            ?: return organizationJoinRequestService.createJoinRequest(domain, userId, null)
        SessionContextProvider.initOrganization(organization)
        return if (organizationUserService.isActiveOrganizationMember(userId)) {
            organizationJoinRequestService.buildMemberLaunchResponse(
                organization = organizationMapper.toResponseDto(organization),
                isOrganizationAdmin = organizationAdminDataFetcher.isCurrentUserActiveOrganizationAdmin()
            )
        } else {
            organizationJoinRequestService.createJoinRequest(domain, userId, organization)
        }
    }

    fun getAllOrganizationsWithLocations(): Collection<OrganizationWithLocations> =
        organizationCache.getAllOrganizations().map { organization ->
            SessionContextProvider.initOrganization(organization)
            OrganizationWithLocations(organization = organization, locations = locationService.getAllLocations())
        }

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getOrganizationLocations(organizationId: UUID): Collection<LocationResponseDto> {
        val organization = organizationCache.getAllOrganizations()
            .find { it.id == organizationId }
            ?: throw LibertyGenericException("The organization with id $organizationId does not exist")
        SessionContextProvider.initOrganization(organization)
        return locationService.getAllLocations()
    }
}
