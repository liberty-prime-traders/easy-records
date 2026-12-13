package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminDataFetcher
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminResponseDto
import app.myliberty.easy_records.organizations.business.core.organization_admin.api.OrganizationAdminService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.CoreEndpoint

@CoreEndpoint
@RestController
@RequestMapping("secured/organization-admins")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrganizationAdminEndpoint(
    private val organizationAdminService: OrganizationAdminService,
    private val organizationAdminDataFetcher: OrganizationAdminDataFetcher,
) {

    @GetMapping
    fun getAdminHistoryForOrganization(): Collection<OrganizationAdminResponseDto> =
        organizationAdminDataFetcher.getAdminHistory()

    @GetMapping("is-admin")
    @PreAuthorize("permitAll()")
    fun isOrganizationAdmin(): ResponseEntity<Boolean> {
        val isAdmin = organizationAdminDataFetcher.isCurrentUserActiveOrganizationAdmin()
        return ResponseEntity.ok(isAdmin)
    }

    @PostMapping("{adminId}")
    fun createOrganizationAdmin(@PathVariable adminId: UUID): OrganizationAdminResponseDto =
        organizationAdminService.createOrganizationAdmin(adminId)

    @PostMapping("terminate/{adminId}")
    fun terminateOrganizationAdmin(@PathVariable adminId: UUID): ResponseEntity<HttpStatus> {
        organizationAdminService.terminateOrganizationAdmin(adminId)
        return ResponseEntity(HttpStatus.NO_CONTENT)
    }
}
