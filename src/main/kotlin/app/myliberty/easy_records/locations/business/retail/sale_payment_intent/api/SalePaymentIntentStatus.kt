package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import app.myliberty.easy_records.util.enums.HasCode

enum class SalePaymentIntentStatus(override val code: String) : HasCode {
    PENDING("PEND"),
    CONFIRMED("CONF"),
    CANCELLED("CNCL");

    fun canMoveTo(targetStatus: SalePaymentIntentStatus): Boolean {
        val isPending = this == PENDING
        val targetIsResolved = targetStatus == CONFIRMED || targetStatus == CANCELLED
        return isPending && targetIsResolved
    }
}
