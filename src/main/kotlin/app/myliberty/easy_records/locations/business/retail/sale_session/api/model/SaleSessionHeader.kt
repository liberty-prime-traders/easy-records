package app.myliberty.easy_records.locations.business.retail.sale_session.api.model

import java.time.OffsetDateTime
import java.util.UUID

data class SaleSessionHeader(
    val referenceNumber: String?,
    val contactId: UUID,
    val soldById: UUID?,
    val dateSold: OffsetDateTime?,
    val notes: String?,
)
