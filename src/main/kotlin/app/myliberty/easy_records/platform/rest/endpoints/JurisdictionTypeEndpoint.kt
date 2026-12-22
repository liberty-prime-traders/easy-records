package app.myliberty.easy_records.platform.rest.endpoints

import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeResponseDto
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeService
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("secured/jurisdiction-types")
@PreAuthorize("@esrPermissions.isPlatformAdmin()")
class JurisdictionTypeEndpoint(private val jurisdictionTypeService: JurisdictionTypeService) {

    @GetMapping
    fun getAll(): Collection<JurisdictionTypeResponseDto> = jurisdictionTypeService.getAll()
}
