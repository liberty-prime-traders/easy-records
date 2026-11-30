package app.myliberty.easy_records.locations.business.retail.sale_payment.api

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.util.business.DisplayFormatters
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import java.math.BigDecimal

object SalePaymentValidator {

    fun guardNotExceedingSaleTotal(totalSubmitted: BigDecimal, receivableTotal: BigDecimal) {
        if (totalSubmitted > receivableTotal)
            throw SaleFailure(SaleFailureCode.Payment.EXCEEDS_SALE_TOTAL, 
                "Payments of ${DisplayFormatters.formatCurrency(totalSubmitted)} exceed " +
                        "sale total of ${DisplayFormatters.formatCurrency(receivableTotal)}"
            )
    }

    fun guardNotExceedingBalance(amount: BigDecimal, remainingBalance: BigDecimal) {
        if (amount > remainingBalance)
            throw SaleFailure(SaleFailureCode.Payment.EXCEEDS_BALANCE, 
                "Payment of ${DisplayFormatters.formatCurrency(amount)} would exceed remaining" +
                        " balance of ${DisplayFormatters.formatCurrency(remainingBalance)}"
            )
    }

    fun guardNotAlreadyVoided(alreadyVoided: Boolean, referenceNumber: String) {
        if (alreadyVoided) {
            throw SaleFailure(
                SaleFailureCode.Payment.ALREADY_VOIDED,
                "Payment $referenceNumber has already been voided"
            )
        }
    }

    fun guardSaleNotVoided(saleStatus: SaleStatus) {
        if (saleStatus == SaleStatus.VOIDED)
            throw SaleFailure(SaleFailureCode.Payment.VOID_ON_VOIDED_SALE, "Cannot void a payment on a voided sale")
    }

    fun guardOpenForPayment(saleStatus: SaleStatus) {
        when (saleStatus) {
            SaleStatus.DRAFT -> throw SaleFailure(SaleFailureCode.Payment.DRAFT_NOT_PAYABLE, 
                "Draft sales do not accept standalone payments; submit payments with the draft itself"
            )
            SaleStatus.VOIDED -> throw SaleFailure(
                SaleFailureCode.Payment.VOIDED_SALE_NOT_PAYABLE,
                "Cannot pay a voided sale"
            )
            SaleStatus.DISCARDED -> throw SaleFailure(
                SaleFailureCode.Payment.DISCARDED_SALE_NOT_PAYABLE,
                "Cannot pay a discarded sale"
            )
            SaleStatus.CONFIRMED -> Unit
        }
    }
}
