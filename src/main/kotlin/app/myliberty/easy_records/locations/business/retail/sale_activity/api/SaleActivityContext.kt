package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import java.util.UUID

data class SaleActivityContext(
    val sessionId: UUID,
    val sessionRef: Long,
    val saleIds: Set<UUID>,
)
