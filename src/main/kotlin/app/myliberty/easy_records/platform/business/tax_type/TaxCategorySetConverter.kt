package app.myliberty.easy_records.platform.business.tax_type

import jakarta.persistence.Converter
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.enums.EnumSetConverter

// A transaction-level tax type stores an empty set as an empty string; the base converter would read that back as null.
@Converter
class TaxCategorySetConverter : EnumSetConverter<TaxCategory>(TaxCategory::class.java) {

    override fun convertToEntityAttribute(value: String?): Set<TaxCategory> =
        if (value.isNullOrBlank()) emptySet() else super.convertToEntityAttribute(value).orEmpty()
}
