package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.org_table_registry.api.OrgTableRegistryResponseDto
import app.myliberty.easy_records.organizations.business.core.org_table_registry.api.OrgTableRegistryService
import app.myliberty.easy_records.organizations.business.core.org_table_registry.api.OrgTableRegistryUpdateDto
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.CoreEndpoint

@CoreEndpoint
@RestController
@RequestMapping("secured/org-table-registries")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrgTableRegistryEndpoint(private val orgTableRegistryService: OrgTableRegistryService) {

    @GetMapping
    fun getAll(): Collection<OrgTableRegistryResponseDto> = orgTableRegistryService.getAll()

    @PutMapping
    fun update(@RequestBody dto: OrgTableRegistryUpdateDto): OrgTableRegistryResponseDto = orgTableRegistryService.update(dto)
}
