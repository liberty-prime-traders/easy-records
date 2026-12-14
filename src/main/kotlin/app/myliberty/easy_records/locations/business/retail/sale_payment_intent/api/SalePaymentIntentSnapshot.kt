package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class SalePaymentIntentSnapshot(
    val id: UUID,
    val referenceNumber: String,
    val saleId: UUID,
    val sessionRef: Long,
    val sessionPaymentKey: UUID,
    val status: SalePaymentIntentStatus,
    val paymentMethodId: UUID,
    val amount: BigDecimal,
    val reference: String?,
    val paymentDate: OffsetDateTime?,
    val salePaymentId: UUID?,
    val cancelReason: SalePaymentIntentCancelReason?,
    val createdById: UUID,
    val createdOn: OffsetDateTime,
)
