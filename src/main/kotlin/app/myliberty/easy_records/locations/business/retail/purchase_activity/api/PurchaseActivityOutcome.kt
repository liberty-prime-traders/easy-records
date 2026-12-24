package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.util.enums.EnumConverter
import app.myliberty.easy_records.util.enums.HasCode
import jakarta.persistence.Converter

enum class PurchaseActivityOutcome(override val code: String) : HasCode {
  SUCCEEDED("SUCD"),
  FAILED("FAIL"),
}

@Converter(autoApply = true)
class PurchaseActivityOutcomeConverter : EnumConverter<PurchaseActivityOutcome>(PurchaseActivityOutcome::class.java)
