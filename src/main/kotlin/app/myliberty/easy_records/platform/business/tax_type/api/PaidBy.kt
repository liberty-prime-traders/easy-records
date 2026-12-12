package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.HasCode

enum class PaidBy(override val code: String) : HasCode {
    PAYER("PAY"),
    BUSINESS("BUS")
}
