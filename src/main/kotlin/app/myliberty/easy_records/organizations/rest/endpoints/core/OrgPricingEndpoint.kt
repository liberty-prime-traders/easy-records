package app.myliberty.easy_records.organizations.rest.endpoints.core

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisInsertDto
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisService
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgPricingCardDto
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("secured/org-pricing")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class OrgPricingEndpoint(private val orgDefaultPriceBasisService: OrgDefaultPriceBasisService) {

    @GetMapping
    fun getCards(): List<OrgPricingCardDto> = orgDefaultPriceBasisService.getCards()

    @PostMapping
    fun change(@RequestBody insertDto: OrgDefaultPriceBasisInsertDto): OrgPricingCardDto =
        orgDefaultPriceBasisService.change(insertDto)
}
