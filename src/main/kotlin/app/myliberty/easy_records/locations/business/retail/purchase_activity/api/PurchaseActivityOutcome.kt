package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.util.enums.HasCode

enum class PurchaseActivityOutcome(override val code: String) : HasCode {
    SUCCEEDED("SUCD"),
    FAILED("FAIL"),
}
