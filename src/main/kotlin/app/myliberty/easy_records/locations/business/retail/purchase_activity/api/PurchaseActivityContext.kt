package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import java.util.UUID

data class PurchaseActivityContext(
    val sessionId: UUID,
    val sessionRef: Long,
    val purchaseId: UUID?,
)
