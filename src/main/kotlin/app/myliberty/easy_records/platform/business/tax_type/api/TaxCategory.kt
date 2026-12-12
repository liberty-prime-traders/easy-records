package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.HasCode

enum class TaxCategory(override val code: String) : HasCode {
    STANDARD("STD"),
    REDUCED("RED"),
    ZERO_RATED("ZRO"),
    EXEMPT("EXM");

    val carriesRate: Boolean
        get() = this == STANDARD || this == REDUCED
}
