package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryChangeDto
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryResponseDto
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryService
import app.myliberty.easy_records.util.annotations.RequiresModule
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RequiresModule(Module.TAXES)
@RestController
@RequestMapping("secured/org-tax-type-default-categories")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrgTaxTypeDefaultCategoryEndpoint(
    private val orgTaxTypeDefaultCategoryFetcher: OrgTaxTypeDefaultCategoryFetcher,
    private val orgTaxTypeDefaultCategoryService: OrgTaxTypeDefaultCategoryService
) {

    @GetMapping("all")
    fun getAll(): List<OrgTaxTypeDefaultCategoryResponseDto> = orgTaxTypeDefaultCategoryFetcher.getAll()

    @PostMapping
    fun changeDefault(
        @RequestBody changeDto: OrgTaxTypeDefaultCategoryChangeDto
    ): List<OrgTaxTypeDefaultCategoryResponseDto> = orgTaxTypeDefaultCategoryService.changeDefault(changeDto)

    @DeleteMapping("{orgTaxTypeDefaultCategoryId}")
    fun deleteFutureDefault(
        @PathVariable orgTaxTypeDefaultCategoryId: UUID
    ): List<OrgTaxTypeDefaultCategoryResponseDto> =
        orgTaxTypeDefaultCategoryService.deleteFutureDefault(orgTaxTypeDefaultCategoryId)
}
