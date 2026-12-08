package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class NewSalePaymentIntent(
    val saleId: UUID,
    val sessionRef: Long,
    val sessionPaymentKey: UUID,
    val paymentMethodId: UUID,
    val amount: BigDecimal,
    val reference: String?,
    val paymentDate: OffsetDateTime?,
)
