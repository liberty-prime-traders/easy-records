package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.SalePaymentIntentEntity
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.SalePaymentIntentMapper
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.SalePaymentIntentRepository
import app.myliberty.easy_records.util.business.DateTimes
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import java.util.UUID

@Service
class SalePaymentIntentService(
    private val salePaymentIntentRepository: SalePaymentIntentRepository,
) {

    // Idempotent on (sessionRef, sessionPaymentKey): a retried request returns the row it already wrote.
    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun record(newSalePaymentIntent: NewSalePaymentIntent): SalePaymentIntentSnapshot {
        val existingIntent = salePaymentIntentRepository.findBySessionRefAndSessionPaymentKey(
            newSalePaymentIntent.sessionRef,
            newSalePaymentIntent.sessionPaymentKey,
        )
        if (existingIntent != null) return SalePaymentIntentMapper.toSnapshot(existingIntent)
        val savedIntent = salePaymentIntentRepository.saveAndFlush(
            SalePaymentIntentEntity(
                saleId = newSalePaymentIntent.saleId,
                sessionRef = newSalePaymentIntent.sessionRef,
                sessionPaymentKey = newSalePaymentIntent.sessionPaymentKey,
                status = SalePaymentIntentStatus.PENDING,
                amount = newSalePaymentIntent.amount,
                paymentMethodId = newSalePaymentIntent.paymentMethodId,
                reference = newSalePaymentIntent.reference,
                paymentDate = newSalePaymentIntent.paymentDate,
            )
        )
        return SalePaymentIntentMapper.toSnapshot(savedIntent)
    }

    // A payment staged before intents existed has no row, so a missing row is not an error.
    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun cancelIfRecorded(saleId: UUID, sessionPaymentKey: UUID, cancelReason: SalePaymentIntentCancelReason): Boolean {
        val intent = salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey)
            ?: return false
        cancel(intent, cancelReason)
        return true
    }

    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun cancelPendingForSale(saleId: UUID, cancelReason: SalePaymentIntentCancelReason): Int {
        val pendingIntents = salePaymentIntentRepository.findBySaleIdAndStatus(saleId, SalePaymentIntentStatus.PENDING)
        pendingIntents.forEach { pendingIntent -> cancel(pendingIntent, cancelReason) }
        return pendingIntents.size
    }

    // Keyed by the session payment key, which SalePaymentAppender echoes back as the clientKey of each new payment.
    @TransactionalOnLocationSchema(propagation = Propagation.MANDATORY)
    fun confirmPosted(saleId: UUID, salePaymentIdBySessionPaymentKey: Map<UUID, UUID>) {
        salePaymentIdBySessionPaymentKey.forEach { (sessionPaymentKey, salePaymentId) ->
            val intent = salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey)
            if (intent != null) confirm(intent, salePaymentId)
        }
    }

    @TransactionalOnLocationSchema(readOnly = true)
    fun listPendingForSale(saleId: UUID): List<SalePaymentIntentSnapshot> =
        salePaymentIntentRepository.findBySaleIdAndStatus(saleId, SalePaymentIntentStatus.PENDING)
            .map(SalePaymentIntentMapper::toSnapshot)
            .sortedBy { it.createdOn }

    @TransactionalOnLocationSchema(readOnly = true)
    fun listPendingForLocation(): List<SalePaymentIntentSnapshot> =
        salePaymentIntentRepository.findByStatusOrderByCreatedOn(SalePaymentIntentStatus.PENDING)
            .map(SalePaymentIntentMapper::toSnapshot)

    private fun confirm(intent: SalePaymentIntentEntity, salePaymentId: UUID) {
        guardCanMoveTo(intent, SalePaymentIntentStatus.CONFIRMED)
        intent.status = SalePaymentIntentStatus.CONFIRMED
        intent.salePaymentId = salePaymentId
        stampResolution(intent)
    }

    private fun cancel(intent: SalePaymentIntentEntity, cancelReason: SalePaymentIntentCancelReason) {
        guardCanMoveTo(intent, SalePaymentIntentStatus.CANCELLED)
        intent.status = SalePaymentIntentStatus.CANCELLED
        intent.cancelReason = cancelReason
        stampResolution(intent)
    }

    private fun stampResolution(intent: SalePaymentIntentEntity) {
        intent.resolvedOn = DateTimes.Offset.Now.organization()
        intent.resolvedById = SessionContextProvider.getUserId()
        salePaymentIntentRepository.saveAndFlush(intent)
    }

    private fun guardCanMoveTo(intent: SalePaymentIntentEntity, targetStatus: SalePaymentIntentStatus) {
        if (intent.status.canMoveTo(targetStatus)) return
        throw SaleFailure(
            SaleFailureCode.PaymentIntent.INVALID_TRANSITION,
            "Payment intent ${intent.requiredReference()} is ${intent.status} and cannot become $targetStatus",
            setOf(intent.saleId),
        )
    }
}
