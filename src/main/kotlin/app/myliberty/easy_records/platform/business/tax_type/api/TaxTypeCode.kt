package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.HasCode

enum class TaxTypeCode(override val code: String) : HasCode {
    VAT("VAT"),
    TOT("TOT")
}
