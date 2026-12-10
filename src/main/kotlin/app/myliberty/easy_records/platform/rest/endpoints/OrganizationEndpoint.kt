package app.myliberty.easy_records.platform.rest.endpoints

import app.myliberty.easy_records.organizations.business.core.location.api.LocationResponseDto
import app.myliberty.easy_records.platform.business.organization.api.OrganizationInsertDto
import app.myliberty.easy_records.platform.business.organization.api.OrganizationResponseDto
import app.myliberty.easy_records.platform.business.organization.api.OrganizationService
import app.myliberty.easy_records.platform.business.organization.api.OrganizationUpdateDto
import app.myliberty.easy_records.platform.business.organization_join_request.api.OrganizationLaunchResponseDto
import app.myliberty.easy_records.util.enums.EsrPermissionNames
import app.myliberty.easy_records.util.enums.EsrRoleNames
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("secured/organizations")
class OrganizationEndpoint(private val organizationService: OrganizationService) {

    @GetMapping
    @PreAuthorize("hasRole('${EsrRoleNames.PLATFORM_ADMIN}')")
    fun getAllOrganizations(): Collection<OrganizationResponseDto> = organizationService.getAllOrganizations()

    @GetMapping("memberships")
    fun getOrganizationsForCurrentUser(): Collection<OrganizationResponseDto> =
        organizationService.getOrganizationsForCurrentUser()

    @PostMapping
    @PreAuthorize("hasAuthority('${EsrPermissionNames.CREATE_ORGANIZATION}')")
    fun createOrganization(@RequestBody dto: OrganizationInsertDto): OrganizationResponseDto =
        organizationService.createOrganization(dto)

    @PutMapping
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun updateOrganization(@RequestBody dto: OrganizationUpdateDto): OrganizationResponseDto =
        organizationService.updateOrganization(dto)

    @DeleteMapping
    @PreAuthorize("@esrPermissions.isOrganizationAdmin()")
    fun deleteOrganization(): ResponseEntity<HttpStatus> {
        organizationService.deleteOrganization()
        return ResponseEntity(HttpStatus.NO_CONTENT)
    }

    @PostMapping("launch/{domain}")
    fun launchOrganization(@PathVariable domain: String): OrganizationLaunchResponseDto =
        organizationService.attemptOrganizationLaunch(domain)

    @GetMapping("/{organizationId}/locations")
    @PreAuthorize("hasRole('${EsrRoleNames.PLATFORM_ADMIN}')")
    fun getOrganizationLocations(
        @PathVariable organizationId: UUID,
    ): Collection<LocationResponseDto> {
        return organizationService.getOrganizationLocations(organizationId)
    }
}
