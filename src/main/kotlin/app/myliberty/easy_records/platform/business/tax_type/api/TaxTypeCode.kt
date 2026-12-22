package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.EnumConverter
import app.myliberty.easy_records.util.enums.HasCode
import jakarta.persistence.Converter

enum class TaxTypeCode(override val code: String) : HasCode {
    VAT("VAT"),
    TOT("TOT"),
    GST("GST"),
    LEVY("LEVY"),
    STAMP_DUTY("STAMP_DUTY"),
    SVC("SVC")
}

@Converter(autoApply = true)
class TaxTypeCodeConverter : EnumConverter<TaxTypeCode>(TaxTypeCode::class.java)
