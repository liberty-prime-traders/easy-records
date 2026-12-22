package app.myliberty.easy_records.locations.business.retail.sale_payment_intent

import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentSnapshot

object SalePaymentIntentMapper {

    fun toSnapshot(salePaymentIntentEntity: SalePaymentIntentEntity) = SalePaymentIntentSnapshot(
        id = salePaymentIntentEntity.requiredId(),
        referenceNumber = salePaymentIntentEntity.requiredReference(),
        saleId = salePaymentIntentEntity.saleId,
        sessionRef = salePaymentIntentEntity.sessionRef,
        sessionPaymentKey = salePaymentIntentEntity.sessionPaymentKey,
        status = salePaymentIntentEntity.status,
        paymentMethodId = salePaymentIntentEntity.paymentMethodId,
        amount = salePaymentIntentEntity.amount,
        reference = salePaymentIntentEntity.reference,
        paymentDate = salePaymentIntentEntity.paymentDate,
        salePaymentId = salePaymentIntentEntity.salePaymentId,
        cancelReason = salePaymentIntentEntity.cancelReason,
        createdById = salePaymentIntentEntity.requiredCreatedById(),
        createdOn = salePaymentIntentEntity.requiredCreatedOn(),
    )
}
