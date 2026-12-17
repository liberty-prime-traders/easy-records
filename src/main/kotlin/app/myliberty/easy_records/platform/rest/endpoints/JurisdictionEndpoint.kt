package app.myliberty.easy_records.platform.rest.endpoints

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionResponseDto
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionService
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("secured/jurisdictions")
@PreAuthorize("@esrPermissions.isPlatformAdmin()")
class JurisdictionEndpoint(
    private val jurisdictionService: JurisdictionService
) {

    @GetMapping
    @PreAuthorize("permitAll()")
    fun getAll(): Collection<JurisdictionResponseDto> = jurisdictionService.getAll()
}
