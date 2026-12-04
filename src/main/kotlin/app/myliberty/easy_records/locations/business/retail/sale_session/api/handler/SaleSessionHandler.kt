package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.ConsolidationActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.consolidation.PendingConsolidationPromoter
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import com.google.common.base.Predicate
import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionAssembler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionCopier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLoader
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.util.enums.SystemContact
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionStartDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionSummaryDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind

@Service
class SaleSessionHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionLoader: SaleSessionLoader,
    private val saleSessionCopier: SaleSessionCopier,
    private val saleSessionAssembler: SaleSessionAssembler,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val pendingConsolidationPromoter: PendingConsolidationPromoter,
    private val saleActivityRecorder: SaleActivityRecorder,
    private val consolidationActivityRecorder: ConsolidationActivityRecorder,
    private val contactService: ContactService,
) {

    @TransactionalOnLocationSchema
    fun start(sessionStartDto: SaleSessionStartDto): SaleSessionResponseDto {
        sessionStartDto.copyFromSaleId?.let { sourceSaleId ->
            val copiedSession = saleSessionCopier.copyFromSale(UUID.randomUUID(), sourceSaleId)
            return openNewSession(copiedSession, SaleActivityAction.SALE_STARTED)
        }
        sessionStartDto.saleId?.let { saleId ->
            saleSessionStore.findOpenSessionForSale(saleId)?.let { existingSession ->
                return saleSessionAssembler.buildResponse(existingSession)
            }
        }
        val sessionId = UUID.randomUUID()
        if (sessionStartDto.saleId != null) {
            val loadedSession = saleSessionLoader.loadFromSale(sessionId, sessionStartDto.saleId)
            return openNewSession(loadedSession, SaleActivityAction.SALE_OPENED)
        }
        val contactId = sessionStartDto.contactId!!
        if (contactId != SystemContact.WALK_IN.id) {
            contactService.requireActiveCustomer(contactId)
        }
        val newSession = saleSessionLoader.newSession(sessionId, contactId)
        return openNewSession(newSession, SaleActivityAction.SALE_STARTED)
    }

    private fun openNewSession(session: SaleSession, saleActivityAction: SaleActivityAction): SaleSessionResponseDto {
        val sessionRef = saleActivityRecorder.allocateSessionRef()
        val sessionWithRef = session.copy(sessionRef = sessionRef)
        saleActivityRecorder.recordSucceeded(
            saleActivityContext = SaleActivityContext(
                sessionId = sessionWithRef.sessionId,
                sessionRef = sessionRef,
                saleIds = listOfNotNull(sessionWithRef.saleId).toSet(),
            ),
            saleActivityAction = saleActivityAction,
        )
        return saleSessionUpdateFinalizer.finalize(sessionWithRef)
    }

    @TransactionalOnLocationSchema
    fun abandon(sessionId: UUID) {
        val abandonedSession = saleSessionStore.loadOrNull(sessionId)
        saleSessionStore.delete(sessionId)
        if (abandonedSession == null) return
        val abandonedContext = abandonedSession.activityContextOrNull() ?: return
        if (abandonedSession.kind == SaleSessionKind.PENDING_CONSOLIDATION) {
            consolidationActivityRecorder.recordDiscarded(abandonedContext)
        } else {
            saleActivityRecorder.recordSucceeded(abandonedContext, SaleActivityAction.SESSION_ABANDONED)
        }
    }

    fun getSessionsForUnsavedSales(mineOnly: Boolean): List<SaleSessionSummaryDto> {
        val predicate: Predicate<SaleSession> = Predicate { saleSession ->
            saleSession.saleId == null && (!mineOnly || saleSession.createdById == SessionContextProvider.getUserId())
        }
        return saleSessionStore.listOpenSessions()
            .filter(predicate::apply)
            .let { saleSessionAssembler.buildSummaries(it) }
    }

    @TransactionalOnLocationSchema(readOnly = true)
    fun acquireSession(sessionId: UUID): SaleSessionResponseDto {
        val session = pendingConsolidationPromoter.promote(saleSessionStore.load(sessionId))
        val visitedSession = session.markVisited(SessionContextProvider.getUserId())
        saleSessionStore.save(visitedSession)
        return saleSessionAssembler.buildResponse(visitedSession)
    }
}
