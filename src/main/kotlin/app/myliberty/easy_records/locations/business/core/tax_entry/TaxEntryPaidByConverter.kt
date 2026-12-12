package app.myliberty.easy_records.locations.business.core.tax_entry

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter
class TaxEntryPaidByConverter : EnumConverter<PaidBy>(PaidBy::class.java)
