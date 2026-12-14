package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.ConsolidationIssueResponse

data class PendingConsolidationAssessment(
    val consolidationIssues: List<ConsolidationIssueResponse>,
) {

    val canGenerateConsolidatedSale: Boolean = consolidationIssues.none { it.blocking }
}
