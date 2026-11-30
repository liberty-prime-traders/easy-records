package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import java.time.OffsetDateTime
import java.util.UUID

data class SaleActivityEntry(
    val id: UUID,
    val action: SaleActivityAction,
    val outcome: SaleActivityOutcome,
    val failureCode: String?,
    val failureMessage: String?,
    val details: List<SaleActivityDetailEntry>,
    val createdOn: OffsetDateTime,
    val createdById: UUID,
    val createdByName: String,
)
