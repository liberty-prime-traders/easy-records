package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import java.math.BigDecimal

data class RevisionPreviewItemDto(
    val severity: RevisionPreviewSeverity,
    val documentReference: String,
    val description: String,
    val effect: String,
    val netProfitChange: BigDecimal? = null,
)
