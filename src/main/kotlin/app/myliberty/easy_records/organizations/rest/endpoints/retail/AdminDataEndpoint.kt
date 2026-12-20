package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.organizations.business.core.org_profile.api.OrgProfileService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.CoreEndpoint

@CoreEndpoint
@RestController
@RequestMapping("secured/admin-data")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class AdminDataEndpoint(
    private val orgProfileService: OrgProfileService,
) {

    @PostMapping("seed-defaults")
    fun seedDefaults(): ResponseEntity<HttpStatus> {
        orgProfileService.applySeedDefaults()
        return ResponseEntity(HttpStatus.OK)
    }

}
