package app.myliberty.easy_records.locations.business.retail.sale_activity

import java.util.UUID

data class SaleActivityLabels(
    val userNamesById: Map<UUID, String>,
    val contactNamesById: Map<UUID, String>,
    val unitNamesById: Map<UUID, String>,
    val adjustmentReasonNamesById: Map<UUID, String>,
)
