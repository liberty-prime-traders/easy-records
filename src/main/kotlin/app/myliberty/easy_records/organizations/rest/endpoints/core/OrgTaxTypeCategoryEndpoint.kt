package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryResponseDto
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.util.annotations.RequiresModule
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RequiresModule(Module.TAXES)
@RestController
@RequestMapping("secured/org-tax-type-categories")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrgTaxTypeCategoryEndpoint(
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService
) {

    @GetMapping("all")
    fun getAll(): List<OrgTaxTypeCategoryResponseDto> = orgTaxTypeCategoryService.getAll()
}
