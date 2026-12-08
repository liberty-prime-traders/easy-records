package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import app.myliberty.easy_records.util.enums.HasCode

enum class SalePaymentIntentCancelReason(override val code: String) : HasCode {
    REMOVED_IN_SESSION("RMSN"),
    SALE_VOIDED("SVOD"),
}
