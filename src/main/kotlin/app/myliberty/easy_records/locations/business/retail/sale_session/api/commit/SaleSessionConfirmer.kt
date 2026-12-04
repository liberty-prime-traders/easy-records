package app.myliberty.easy_records.locations.business.retail.sale_session.api.commit

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.ConfirmedSalePersister
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSaveResultApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.SessionToSaveRequestMapper
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionConfirmer(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionAssembler: SaleSessionAssembler,
    private val saleSessionValidator: SaleSessionValidator,
    private val sessionToSaveRequestMapper: SessionToSaveRequestMapper,
    private val confirmedSalePersister: ConfirmedSalePersister,
    private val saleActivityRecorder: SaleActivityRecorder,
    private val salePaymentIntentService: SalePaymentIntentService,
) {

    @TransactionalOnLocationSchema
    fun confirm(sessionId: UUID): SaleSessionResponseDto {
        val saleSession = saleSessionValidator.validatedForSave(
            saleSessionStore.load(sessionId),
            SaleSessionAction.CONFIRM,
        )
        saleSessionValidator.guardNonEmptyLines(saleSession)
        saleSessionValidator.guardWalkInFullyCovered(saleSession)
        saleSessionValidator.guardPaymentsWithinTotal(saleSession)
        val saleSaveRequest = sessionToSaveRequestMapper.toSaleSaveRequest(saleSession)
        val saleSaveResult = confirmedSalePersister.confirm(saleSaveRequest)
        salePaymentIntentService.confirmPosted(saleSaveResult.saleId, saleSaveResult.postedSalePaymentIdsByClientKey)
        val saleSessionAfterSave = SaleSaveResultApplier.apply(saleSession, saleSaveResult)
        if (saleSession.saleId == null) {
            saleActivityRecorder.attachSaleToSession(saleSession.sessionId, saleSaveResult.saleId)
        }
        val saleSessionResponseDto = saleSessionAssembler.buildResponse(saleSessionAfterSave)
        saleSessionAfterSave.activityContextOrNull()?.let {
            saleActivityRecorder.recordSucceeded(it, SaleActivityAction.SALE_CONFIRMED)
        }
        saleSessionStore.delete(sessionId)
        return saleSessionResponseDto
    }
}
