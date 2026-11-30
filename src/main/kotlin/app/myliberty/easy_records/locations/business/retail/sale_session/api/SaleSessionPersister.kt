package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveResult
import app.myliberty.easy_records.locations.business.retail.sale.api.ConfirmedSalePersister
import app.myliberty.easy_records.locations.business.retail.sale.api.DraftSalePersister
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleVoidCreateDto
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SessionToSaveRequestMapper
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionTotalsCalculator
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class SaleSessionPersister(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionAssembler: SaleSessionAssembler,
    private val saleSessionValidator: SaleSessionValidator,
    private val sessionToSaveRequestMapper: SessionToSaveRequestMapper,
    private val draftSalePersister: DraftSalePersister,
    private val confirmedSalePersister: ConfirmedSalePersister,
    private val saleUpdater: SaleUpdater,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    @TransactionalOnLocationSchema
    fun saveDraft(sessionId: UUID): SaleSessionResponseDto {
        val saleSession = loadAndValidate(sessionId, SaleSessionAction.SAVE_DRAFT)
        val saleSaveRequest = sessionToSaveRequestMapper.toSaleSaveRequest(saleSession)
        val saleSaveResult = draftSalePersister.saveDraft(saleSaveRequest)
        val saleSessionAfterSave = applySaleSaveResult(saleSession, saleSaveResult)
        attachSaleOnFirstSave(saleSession, saleSaveResult)
        val saleSessionWithTotals = SaleSessionTotalsCalculator.recompute(saleSessionAfterSave)
        saleSessionStore.save(saleSessionWithTotals)
        recordSucceeded(saleSessionWithTotals, SaleActivityAction.DRAFT_SAVED)
        return saleSessionAssembler.buildResponse(saleSessionWithTotals)
    }

    @TransactionalOnLocationSchema
    fun confirm(sessionId: UUID): SaleSessionResponseDto {
        val saleSession = loadAndValidate(sessionId, SaleSessionAction.CONFIRM)
        saleSessionValidator.guardNonEmptyLines(saleSession)
        saleSessionValidator.guardWalkInFullyCovered(saleSession)
        saleSessionValidator.guardPaymentsWithinTotal(saleSession)
        val saleSaveRequest = sessionToSaveRequestMapper.toSaleSaveRequest(saleSession)
        val saleSaveResult = confirmedSalePersister.confirm(saleSaveRequest)
        val saleSessionAfterSave = applySaleSaveResult(saleSession, saleSaveResult)
        attachSaleOnFirstSave(saleSession, saleSaveResult)
        val saleSessionResponseDto = saleSessionAssembler.buildResponse(saleSessionAfterSave)
        recordSucceeded(saleSessionAfterSave, SaleActivityAction.SALE_CONFIRMED)
        saleSessionStore.delete(sessionId)
        return saleSessionResponseDto
    }

    @TransactionalOnLocationSchema
    fun voidSale(sessionId: UUID, saleSessionVoidDto: SaleSessionVoidDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, SaleSessionAction.VOID_SALE)
        val saleId = saleSession.saleId
        if (saleId == null) {
            recordSucceeded(saleSession, SaleActivityAction.SALE_DISCARDED)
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

    private fun attachSaleOnFirstSave(saleSession: SaleSession, saleSaveResult: SaleSaveResult) {
        if (saleSession.saleId != null) return
        saleActivityRecorder.attachSaleToSession(saleSession.sessionId, saleSaveResult.saleId)
    }

    private fun recordSucceeded(saleSession: SaleSession, saleActivityAction: SaleActivityAction) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        saleActivityRecorder.recordSucceeded(saleActivityContext, saleActivityAction)
    }

    private fun loadAndValidate(sessionId: UUID, action: SaleSessionAction): SaleSession {
        val saleSession = saleSessionStore.load(sessionId)
        saleSessionValidator.guardAllowed(saleSession, action)
        val saleSessionWithTotals = SaleSessionTotalsCalculator.recompute(saleSession)
        saleSessionValidator.validate(saleSessionWithTotals)
        saleSessionValidator.guardNoInactiveProducts(saleSessionWithTotals)
        return saleSessionWithTotals
    }

    private fun applySaleSaveResult(saleSession: SaleSession, saleSaveResult: SaleSaveResult): SaleSession {
        val now = DateTimes.Offset.Now.organization()
        val userId = SessionContextProvider.getUserId()
        return saleSession.copy(
            saleId = saleSaveResult.saleId,
            saleVersion = saleSaveResult.newVersion,
            productsReservedAtVersion = saleSession.productsVersion,
            originalStatus = saleSaveResult.saleStatus,
            lastUpdatedAt = now,
            lastAccessedAt = now,
            lastAccessedById = userId,
            header = saleSession.header.copy(
                referenceNumber = saleSaveResult.saleReferenceNumber,
                dateSold = saleSaveResult.dateSold,
                soldById = saleSaveResult.soldById,
            ),
            saleLines = saleSession.saleLines.map { saleSessionLine ->
                val newSaleLineId = saleSaveResult.saleLineIdsByClientKey[saleSessionLine.identity.key()]
                if (newSaleLineId != null && !saleSessionLine.identity.isPersisted()) {
                    saleSessionLine.copy(identity = SessionIdentity.persisted(newSaleLineId))
                } else saleSessionLine
            },
            saleAdjustments = saleSession.saleAdjustments.map { saleSessionAdjustment ->
                val newSaleAdjustmentId = saleSaveResult.saleAdjustmentIdsByClientKey[saleSessionAdjustment.identity.key()]
                val updatedIdentity = if (newSaleAdjustmentId != null && !saleSessionAdjustment.identity.isPersisted()) {
                    SessionIdentity.persisted(newSaleAdjustmentId)
                } else saleSessionAdjustment.identity
                val updatedRelatedSaleLineIdentity = saleSessionAdjustment.relatedSaleLineIdentity?.let { relatedSaleLineIdentity ->
                    val newSaleLineId = saleSaveResult.saleLineIdsByClientKey[relatedSaleLineIdentity.key()]
                    if (newSaleLineId != null && !relatedSaleLineIdentity.isPersisted()) {
                        SessionIdentity.persisted(newSaleLineId)
                    } else relatedSaleLineIdentity
                }
                saleSessionAdjustment.copy(identity = updatedIdentity, relatedSaleLineIdentity = updatedRelatedSaleLineIdentity)
            },
            salePayments = saleSession.salePayments.map { saleSessionPayment ->
                val persistedSalePayment = saleSaveResult.persistedSalePaymentsByClientKey[saleSessionPayment.identity.key()]
                if (persistedSalePayment != null && !saleSessionPayment.identity.isPersisted()) {
                    saleSessionPayment.copy(
                        identity = SessionIdentity.persisted(persistedSalePayment.id),
                        paymentDate = persistedSalePayment.paymentDate,
                    )
                } else saleSessionPayment
            },
        )
    }
}
