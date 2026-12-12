package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.util.enums.HasCode

enum class PriceBasis(override val code: String) : HasCode {
    INCLUDES_TAX("INC"),
    EXCLUDES_TAX("EXC")
}
