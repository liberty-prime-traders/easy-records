package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.ConsolidationActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationPromoter
import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.ConsolidationGenerateInput
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.ReviewedProductLines
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.SaleConsolidationGenerator
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.SaleConsolidationStarter
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleConsolidationRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
@TransactionalOnLocationSchema
class SaleConsolidationHandler(
    private val saleConsolidationStarter: SaleConsolidationStarter,
    private val saleConsolidationGenerator: SaleConsolidationGenerator,
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val pendingConsolidationPromoter: PendingConsolidationPromoter,
    private val consolidationActivityRecorder: ConsolidationActivityRecorder,
) {

    fun consolidate(saleConsolidationRequestDto: SaleConsolidationRequestDto): SaleSessionResponseDto =
        try {
            saleConsolidationStarter.start(saleConsolidationRequestDto.saleIds)
        } catch (failure: SaleFailure) {
            consolidationActivityRecorder.recordStartFailed(saleConsolidationRequestDto.saleIds.toSet(), failure)
            throw failure
        }

    fun generate(sessionId: UUID): SaleSessionResponseDto {
        val loadedSession = saleSessionStore.load(sessionId)
        return try {
            generatePending(sessionId, loadedSession)
        } catch (failure: SaleFailure) {
            consolidationActivityRecorder.recordGenerateFailed(
                pendingContext = loadedSession.activityContextOrNull(),
                sourceSaleIds = loadedSession.pendingConsolidation?.sourceSales?.map { it.saleId }?.toSet().orEmpty(),
                failure = failure,
            )
            throw failure
        }
    }

    private fun generatePending(sessionId: UUID, loadedSession: SaleSession): SaleSessionResponseDto {
        val pendingSession = pendingConsolidationPromoter.promote(loadedSession)
        saleSessionValidator.guardAllowed(pendingSession, SaleSessionAction.GENERATE_CONSOLIDATED_SALE)
        if (pendingSession !== loadedSession) {
            saleSessionStore.save(pendingSession)
            throw SaleFailure(
                SaleFailureCode.Consolidation.PRODUCTS_NOT_COMBINABLE_RELOAD,
                "Some products still cannot be combined. Reload this page to see them"
            )
        }
        return saleConsolidationGenerator.generate(
            ConsolidationGenerateInput(
                sourceSales = pendingSession.requiredPendingConsolidation().sourceSales,
                reviewedProductLines = ReviewedProductLines.of(pendingSession),
                pendingSessionId = sessionId,
            )
        )
    }
}
