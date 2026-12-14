package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.util.enums.HasCode

enum class StockCountUncountedDecision(override val code: String) : HasCode {
    ZERO("ZERO"), IGNORE("IGN")
}
