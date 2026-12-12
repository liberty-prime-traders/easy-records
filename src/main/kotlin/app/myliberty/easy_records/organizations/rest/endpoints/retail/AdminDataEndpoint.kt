package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.api.SaleActivityBackfillOutcome
import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.api.SaleActivityBackfiller
import app.myliberty.easy_records.organizations.business.core.org_profile.api.OrgProfileService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import app.myliberty.easy_records.util.annotations.CoreEndpoint

@CoreEndpoint
@RestController
@RequestMapping("secured/admin-data")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class AdminDataEndpoint(
    private val orgProfileService: OrgProfileService,
    private val saleActivityBackfiller: SaleActivityBackfiller,
    private val orgTaxTypeDefaultCategoryService: OrgTaxTypeDefaultCategoryService,
) {

    @PostMapping("seed-defaults")
    fun seedDefaults(): ResponseEntity<HttpStatus> {
        orgProfileService.applySeedDefaults()
        return ResponseEntity(HttpStatus.OK)
    }

    @PostMapping("org-tax-type-default-category/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillOrgTaxTypeDefaultCategory() = orgTaxTypeDefaultCategoryService.backfillMissingDefaults()

    @PostMapping("sale-activity/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillSaleActivity() = saleActivityBackfiller.startBackfillAllLocations()

    @PostMapping("sale-activity/backfill/preview")
    fun previewSaleActivityBackfill(): SaleActivityBackfillOutcome = saleActivityBackfiller.previewAllLocations()
}
