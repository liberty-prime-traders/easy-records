package app.myliberty.easy_records.locations.business.retail.sale_session.api.commit

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleVoidCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionVoidDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionVoider(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionAssembler: SaleSessionAssembler,
    private val saleSessionValidator: SaleSessionValidator,
    private val saleUpdater: SaleUpdater,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    @TransactionalOnLocationSchema
    fun voidSale(sessionId: UUID, saleSessionVoidDto: SaleSessionVoidDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.VOID_SALE)
        val saleId = saleSession.saleId
        if (saleId == null) {
            saleSession.activityContextOrNull()?.let {
                saleActivityRecorder.recordSucceeded(it, SaleActivityAction.SALE_DISCARDED)
            }
            saleSessionStore.delete(sessionId)
            return saleSessionAssembler.buildResponse(saleSession)
        }
        val saleSummary = saleUpdater.voidSale(
            SaleVoidCreateDto(saleId, StringUtils.normalize(saleSessionVoidDto.reason)),
            saleSession.activityContextOrNull(),
        )
        val now = DateTimes.Offset.Now.organization()
        val saleSessionAfterVoid = saleSession.copy(
            originalStatus = saleSummary.status,
            lastUpdatedAt = now,
            lastAccessedById = SessionContextProvider.getUserId(),
            lastAccessedAt = now,
        )
        val saleSessionResponseDto = saleSessionAssembler.buildResponse(saleSessionAfterVoid)
        saleSessionStore.delete(sessionId)
        return saleSessionResponseDto
    }
}
