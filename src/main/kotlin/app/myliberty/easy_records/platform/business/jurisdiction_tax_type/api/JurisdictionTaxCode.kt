package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.util.enums.HasCode

enum class JurisdictionTaxCode(override val code: String) : HasCode {
    KE_VAT("KE_VAT"),
    KE_TOT("KE_TOT")
}
