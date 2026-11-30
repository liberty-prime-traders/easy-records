package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import java.math.BigDecimal
import java.util.UUID

// Short-lived: deleted with the sale activity backfill once every organization has run it.
// One change recovered from the audit tables; the ids are labelled by the backfill, which owns no tables.
data class SaleActivityBackfillEvent(
    val saleId: UUID,
    val occurredOnEpochMillis: Long,
    val createdById: UUID,
    val action: SaleActivityAction,
    val beforeValue: String?,
    val afterValue: String?,
    val locationProductId: UUID?,
    val paymentMethodId: UUID?,
    val amount: BigDecimal?,
    val reason: String?,
    val adjustmentReasonId: UUID?,
    val lineScoped: Boolean?,
    val unitId: UUID?,
    val previousUnitId: UUID?,
)
