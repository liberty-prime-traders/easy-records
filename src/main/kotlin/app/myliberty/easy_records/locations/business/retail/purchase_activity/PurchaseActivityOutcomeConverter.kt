package app.myliberty.easy_records.locations.business.retail.purchase_activity

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityOutcome
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class PurchaseActivityOutcomeConverter : EnumConverter<PurchaseActivityOutcome>(PurchaseActivityOutcome::class.java)
