package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.util.enums.EnumConverter
import app.myliberty.easy_records.util.enums.HasCode
import jakarta.persistence.Converter

enum class JurisdictionTaxCode(override val code: String) : HasCode {
    KE_VAT("KE_VAT"),
    KE_TOT("KE_TOT"),
    KE_GST("KE_GST"),
    KE_STAMP_DUTY("KE_STAMP_DUTY"),
    KE_SVC("KE_SVC"),
    UK_LEVY("UK_LEVY")
}

@Converter(autoApply = true)
class JurisdictionTaxCodeConverter : EnumConverter<JurisdictionTaxCode>(JurisdictionTaxCode::class.java)
