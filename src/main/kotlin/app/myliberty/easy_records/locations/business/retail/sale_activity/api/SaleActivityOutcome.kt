package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.util.enums.HasCode

enum class SaleActivityOutcome(override val code: String) : HasCode {
    SUCCEEDED("SUCD"),
    FAILED("FAIL"),
}
