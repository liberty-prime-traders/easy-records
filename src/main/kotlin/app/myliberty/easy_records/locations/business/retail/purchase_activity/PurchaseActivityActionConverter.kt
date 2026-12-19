package app.myliberty.easy_records.locations.business.retail.purchase_activity

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class PurchaseActivityActionConverter : EnumConverter<PurchaseActivityAction>(PurchaseActivityAction::class.java)
