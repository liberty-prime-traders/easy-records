package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityLog
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind
import org.springframework.stereotype.Component

// The session store is written after the database commit, so a store failure can leave a session that never learned
// its draft exists. Retrying would save a second draft; this rebuilds the session from the draft the first save made.
@Component
class SaleSessionDraftRecovery(
    private val saleActivityLog: SaleActivityLog,
    private val saleSessionLoader: SaleSessionLoader,
) {

    fun recoverIfAlreadySaved(saleSession: SaleSession): SaleSession {
        if (saleSession.saleId != null || saleSession.kind != SaleSessionKind.SALE) return saleSession
        val savedSaleId = saleActivityLog.draftSaleIdOfSession(saleSession.sessionId) ?: return saleSession
        val loadedSaleSession = saleSessionLoader.loadFromSale(saleSession.sessionId, savedSaleId)
        return SaleSessionTotalsCalculator.recompute(
            loadedSaleSession.copy(
                createdById = saleSession.createdById,
                createdAt = saleSession.createdAt,
                sessionRef = saleSession.sessionRef,
            )
        )
    }
}
