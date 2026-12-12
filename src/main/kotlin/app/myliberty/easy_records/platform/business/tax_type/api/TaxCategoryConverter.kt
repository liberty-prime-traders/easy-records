package app.myliberty.easy_records.platform.business.tax_type.api

import jakarta.persistence.Converter
import app.myliberty.easy_records.util.enums.EnumConverter

@Converter(autoApply = true)
class TaxCategoryConverter : EnumConverter<TaxCategory>(TaxCategory::class.java)
