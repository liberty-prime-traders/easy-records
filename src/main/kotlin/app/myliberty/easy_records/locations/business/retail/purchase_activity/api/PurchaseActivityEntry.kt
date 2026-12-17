package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import java.time.OffsetDateTime
import java.util.UUID

data class PurchaseActivityEntry(
    val id: UUID,
    val action: PurchaseActivityAction,
    val outcome: PurchaseActivityOutcome,
    val failureCode: String?,
    val failureMessage: String?,
    val details: Map<String, Any?>?,
    val createdOn: OffsetDateTime,
    val createdById: UUID,
    val createdByName: String,
)
