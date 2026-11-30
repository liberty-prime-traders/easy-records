package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

import java.util.UUID

// Short-lived: deleted with the rest of the sale activity backfill once every organization has run it.
data class SaleActivityBackfillBatch(
    val lastSaleId: UUID,
    val saleCount: Int,
    val salesWithoutAuditHistoryCount: Int,
    val activityRowCount: Int,
)
