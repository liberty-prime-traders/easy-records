package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import java.util.UUID

// Short-lived: deleted with the sale activity backfill once every organization has run it.
data class SaleActivityBackfillInsert(
    val referenceNumber: String,
    val saleId: UUID,
    val sessionId: UUID,
    val sessionRef: Long,
    val action: SaleActivityAction,
    val createdById: UUID,
    val occurredOnEpochMillis: Long,
    val details: Map<SaleActivityDetail, Any?>,
)
