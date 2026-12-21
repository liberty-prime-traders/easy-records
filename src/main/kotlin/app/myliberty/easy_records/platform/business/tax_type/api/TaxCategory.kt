package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.EnumConverter
import app.myliberty.easy_records.util.enums.HasCode
import jakarta.persistence.Converter

enum class TaxCategory(override val code: String, val label: String) : HasCode {
    STANDARD("STD", "Standard"),
    REDUCED("RED", "Reduced"),
    ZERO_RATED("ZRO", "Zero-rated"),
    EXEMPT("EXM", "Exempt")
}

@Converter(autoApply = true)
class TaxCategoryConverter : EnumConverter<TaxCategory>(TaxCategory::class.java)
