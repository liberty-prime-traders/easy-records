package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class TaxTypeCodeConverter : EnumConverter<TaxTypeCode>(TaxTypeCode::class.java)
