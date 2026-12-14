package app.myliberty.easy_records.locations.business.retail.sale_session.api.commit

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.DraftSalePersister
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSaveResultApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionTotalsCalculator
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.SessionToSaveRequestMapper
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionDraftSaver(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionAssembler: SaleSessionAssembler,
    private val saleSessionValidator: SaleSessionValidator,
    private val sessionToSaveRequestMapper: SessionToSaveRequestMapper,
    private val draftSalePersister: DraftSalePersister,
    private val saleActivityRecorder: SaleActivityRecorder,
    private val salePaymentIntentService: SalePaymentIntentService,
    private val saleSessionDraftRecovery: SaleSessionDraftRecovery,
) {

    data class DraftSaveOutcome(
        val saleSession: SaleSession,
        val postedSalePaymentIdsBySessionPaymentKey: Map<UUID, UUID>,
    )

    @TransactionalOnLocationSchema
    fun saveDraft(sessionId: UUID): SaleSessionResponseDto {
        val storedSaleSession = saleSessionDraftRecovery.recoverIfAlreadySaved(saleSessionStore.load(sessionId))
        val draftSaveOutcome = validateAndSave(storedSaleSession)
        val savedSaleSession = draftSaveOutcome.saleSession
        salePaymentIntentService.confirmPosted(
            savedSaleSession.requiredSaleId(),
            draftSaveOutcome.postedSalePaymentIdsBySessionPaymentKey,
        )
        saleSessionStore.save(savedSaleSession)
        return saleSessionAssembler.buildResponse(savedSaleSession)
    }

    fun validateAndSave(saleSession: SaleSession): DraftSaveOutcome =
        saveDraftAndRecord(saleSessionValidator.validatedForSave(saleSession, SaleSessionAction.SAVE_DRAFT))

    private fun saveDraftAndRecord(saleSession: SaleSession): DraftSaveOutcome {
        val saleSessionToSave = withoutUnpostedWalkInPayments(saleSession)
        val saleSaveRequest = sessionToSaveRequestMapper.toSaleSaveRequest(saleSessionToSave)
        val saleSaveResult = draftSalePersister.saveDraft(saleSaveRequest)
        val saleSessionAfterSave = SaleSaveResultApplier.apply(saleSession, saleSaveResult)
        if (saleSession.saleId == null) {
            saleActivityRecorder.attachSaleToSession(saleSession.sessionId, saleSaveResult.saleId)
        }
        val saleSessionWithTotals = SaleSessionTotalsCalculator.recompute(saleSessionAfterSave)
        saleSessionWithTotals.activityContextOrNull()?.let {
            saleActivityRecorder.recordSucceeded(it, SaleActivityAction.DRAFT_SAVED)
        }
        return DraftSaveOutcome(saleSessionWithTotals, saleSaveResult.postedSalePaymentIdsByClientKey)
    }

    // Walk-in payments are posted only by confirm, so a walk-in draft save leaves the unposted ones in the session.
    private fun withoutUnpostedWalkInPayments(saleSession: SaleSession): SaleSession {
        if (!saleSession.isWalkIn()) return saleSession
        val postedSalePayments = saleSession.salePayments.filter { it.identity.isPersisted() }
        return SaleSessionTotalsCalculator.recompute(saleSession.copy(salePayments = postedSalePayments))
    }
}
