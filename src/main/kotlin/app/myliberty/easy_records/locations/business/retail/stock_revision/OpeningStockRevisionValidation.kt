package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.util.exceptions.BlockingProblem

sealed interface OpeningStockRevisionValidation {
    data class Rejected(val problems: List<BlockingProblem>) : OpeningStockRevisionValidation
    data class Accepted(val validatedOpeningStockRevision: ValidatedOpeningStockRevision) :
        OpeningStockRevisionValidation
}
