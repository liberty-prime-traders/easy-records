package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.last_purchase_cost_backfill.api.LastPurchaseCostBackfiller
import app.myliberty.easy_records.locations.business.retail.purchase_movement_context_backfill.api.PurchaseMovementContextBackfiller
import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.api.SaleActivityBackfiller
import app.myliberty.easy_records.locations.business.retail.sale_cogs_backfill.api.SaleLineCogsBackfiller
import app.myliberty.easy_records.locations.business.retail.stock_adjustment_backfill.api.StockAdjustmentBackfiller
import app.myliberty.easy_records.organizations.business.core.org_profile.api.OrgProfileService
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("secured/admin-data")
@PreAuthorize("@esrPermissions.isOrganizationAdmin()")
class AdminDataEndpoint(
    private val orgProfileService: OrgProfileService,
    private val saleLineCogsBackfiller: SaleLineCogsBackfiller,
    private val stockAdjustmentBackfiller: StockAdjustmentBackfiller,
    private val purchaseMovementContextBackfiller: PurchaseMovementContextBackfiller,
    private val lastPurchaseCostBackfiller: LastPurchaseCostBackfiller,
    private val saleActivityBackfiller: SaleActivityBackfiller,
) {

    @PostMapping("seed-defaults")
    fun seedDefaults(): ResponseEntity<HttpStatus> {
        orgProfileService.applySeedDefaults()
        return ResponseEntity(HttpStatus.OK)
    }

    @PostMapping("sale-line-cogs/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillSaleLineCogs() = saleLineCogsBackfiller.startBackfillAllLocations()

    @PostMapping("stock-adjustment/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillStockAdjustments() = stockAdjustmentBackfiller.startBackfillAllLocations()

    @PostMapping("purchase-movement-context/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillPurchaseMovementContext() = purchaseMovementContextBackfiller.startBackfillAllLocations()

    @PostMapping("last-purchase-cost/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillLastPurchaseCost() = lastPurchaseCostBackfiller.startBackfillAllLocations()

    @PostMapping("sale-activity/backfill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun backfillSaleActivity(@RequestParam(defaultValue = "false") dryRun: Boolean) =
        saleActivityBackfiller.startBackfillAllLocations(dryRun)
}
