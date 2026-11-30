package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.api

import app.myliberty.easy_records.locations.business.retail.sale_activity_backfill.SaleActivityBackfillResult

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
data class SaleActivityBackfillOutcome(
    val locations: List<SaleActivityBackfillResult>,
    val failedLocationNames: List<String>,
)
