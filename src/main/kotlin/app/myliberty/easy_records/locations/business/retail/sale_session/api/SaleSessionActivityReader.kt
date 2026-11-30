package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityEntry
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityLog
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class SaleSessionActivityReader(
    private val saleSessionStore: SaleSessionStore,
    private val saleActivityLog: SaleActivityLog,
) {

    fun activityFor(sessionId: UUID): List<SaleActivityEntry> {
        val saleSession = saleSessionStore.load(sessionId)
        return saleActivityLog.entriesFor(sessionId, saleSession.saleId)
    }
}
