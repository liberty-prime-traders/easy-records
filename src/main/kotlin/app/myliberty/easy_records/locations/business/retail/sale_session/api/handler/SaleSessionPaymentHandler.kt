package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentAdder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentRemover
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionPaymentHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleSessionDraftRecovery: SaleSessionDraftRecovery,
    private val sessionPaymentAdder: SessionPaymentAdder,
    private val sessionPaymentRemover: SessionPaymentRemover,
) {

    @TransactionalOnLocationSchema
    fun add(sessionId: UUID, paymentAddDto: SaleSessionPaymentAddDto): SaleSessionResponseDto {
        val saleSession = saleSessionDraftRecovery.recoverIfAlreadySaved(saleSessionStore.load(sessionId))
        saleSessionValidator.canAddPayments(saleSession)
        return sessionPaymentAdder.add(saleSession, paymentAddDto)
    }

    @TransactionalOnLocationSchema
    fun remove(sessionId: UUID, paymentRemoveDto: SaleSessionPaymentRemoveDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.REMOVE_PAYMENT)
        return sessionPaymentRemover.remove(saleSession, paymentRemoveDto)
    }
}
