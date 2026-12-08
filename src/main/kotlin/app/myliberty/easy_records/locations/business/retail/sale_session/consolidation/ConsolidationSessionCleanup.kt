package app.myliberty.easy_records.locations.business.retail.sale_session.consolidation

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleHeaderDto
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ConsolidationSessionCleanup(private val saleSessionStore: SaleSessionStore) {

    // The store writes after the commit itself, in call order, so the replaced sessions go before the new one is saved.
    fun replace(newSession: SaleSession, sourceSaleHeaders: List<SaleHeaderDto>, pendingSessionId: UUID?) {
        sourceSaleHeaders.forEach { sourceSaleHeader ->
            saleSessionStore.findOpenSessionForSale(sourceSaleHeader.id)
                ?.let { saleSessionStore.delete(it.sessionId) }
        }
        pendingSessionId?.let { saleSessionStore.delete(it) }
        saleSessionStore.save(newSession)
    }
}
