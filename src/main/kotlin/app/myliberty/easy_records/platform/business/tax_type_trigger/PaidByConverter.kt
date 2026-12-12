package app.myliberty.easy_records.platform.business.tax_type_trigger

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class PaidByConverter : EnumConverter<PaidBy>(PaidBy::class.java)
