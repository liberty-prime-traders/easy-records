package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionPayment
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.util.business.DisplayFormatters
import org.springframework.stereotype.Component

@Component
class SessionPaymentActivityRecorder(
    private val saleActivityRecorder: SaleActivityRecorder,
    private val paymentMethodDataFetcher: PaymentMethodDataFetcher,
) {

    fun record(saleSession: SaleSession, saleActivityAction: SaleActivityAction, saleSessionPayment: SaleSessionPayment) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        saleActivityRecorder.recordSucceeded(
            saleActivityContext,
            saleActivityAction,
            mapOf(
                SaleActivityDetail.PAYMENT_METHOD to paymentMethodDataFetcher.getNamesById()[saleSessionPayment.paymentMethodId],
                SaleActivityDetail.AMOUNT to DisplayFormatters.formatCurrency(saleSessionPayment.amount),
            )
        )
    }
}
