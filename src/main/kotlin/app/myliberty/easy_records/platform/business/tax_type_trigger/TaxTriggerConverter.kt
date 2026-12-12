package app.myliberty.easy_records.platform.business.tax_type_trigger

import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class TaxTriggerConverter : EnumConverter<TaxTrigger>(TaxTrigger::class.java)
