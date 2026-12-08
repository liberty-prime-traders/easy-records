package app.myliberty.easy_records.locations.business.retail.sale_payment_intent

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentStatus
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class SalePaymentIntentStatusConverter : EnumConverter<SalePaymentIntentStatus>(SalePaymentIntentStatus::class.java)
