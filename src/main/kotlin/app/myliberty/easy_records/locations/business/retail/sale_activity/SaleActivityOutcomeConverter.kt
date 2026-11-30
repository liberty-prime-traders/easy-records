package app.myliberty.easy_records.locations.business.retail.sale_activity

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityOutcome
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class SaleActivityOutcomeConverter : EnumConverter<SaleActivityOutcome>(SaleActivityOutcome::class.java)
