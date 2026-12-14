package app.myliberty.easy_records.locations.business.retail.sale_payment_intent

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentCancelReason
import app.myliberty.easy_records.util.enums.EnumConverter
import jakarta.persistence.Converter

@Converter(autoApply = true)
class SalePaymentIntentCancelReasonConverter :
    EnumConverter<SalePaymentIntentCancelReason>(SalePaymentIntentCancelReason::class.java)
