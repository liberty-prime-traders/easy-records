package app.myliberty.easy_records.locations.business.retail.sale_session.api.dto

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind

data class SaleSessionSummaryDto(
    val id: UUID,
    val createdBy: String,
    val createdAt: OffsetDateTime,
    val lastUpdatedAt: OffsetDateTime,
    val lastAccessedBy: String,
    val lastAccessedAt: OffsetDateTime,
    val contactLabel: String,
    val receivableTotal: BigDecimal,
    val kind: SaleSessionKind,
)
