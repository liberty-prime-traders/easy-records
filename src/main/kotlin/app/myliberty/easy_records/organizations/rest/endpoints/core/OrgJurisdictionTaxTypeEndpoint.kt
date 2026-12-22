package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeInsertDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeResponseDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeService
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeUpdateDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.AvailableTaxTypeData
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxesTreeBuilder
import app.myliberty.easy_records.util.ui_models.TreeNodeWithData
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.TAXES)
@RestController
@RequestMapping("secured/org-tax-types")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrgJurisdictionTaxTypeEndpoint(
    private val orgJurisdictionTaxTypeService: OrgJurisdictionTaxTypeService,
    private val jurisdictionTaxesTreeBuilder: JurisdictionTaxesTreeBuilder
) {

    @GetMapping
    fun getAll(): List<OrgJurisdictionTaxTypeResponseDto> = orgJurisdictionTaxTypeService.getAll()

    @GetMapping("available")
    fun getTree(): List<TreeNodeWithData<UUID, AvailableTaxTypeData>> = jurisdictionTaxesTreeBuilder.getAvailableTaxTypes()

    @PostMapping
    fun createAll(@RequestBody dtos: List<OrgJurisdictionTaxTypeInsertDto>): List<OrgJurisdictionTaxTypeResponseDto> =
        orgJurisdictionTaxTypeService.createAll(dtos)

    @PutMapping
    fun update(@RequestBody dto: OrgJurisdictionTaxTypeUpdateDto): OrgJurisdictionTaxTypeResponseDto =
        orgJurisdictionTaxTypeService.update(dto)
}
