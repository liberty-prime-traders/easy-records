package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class JurisdictionTaxCodeConverter : EnumConverter<JurisdictionTaxCode>(JurisdictionTaxCode::class.java)
