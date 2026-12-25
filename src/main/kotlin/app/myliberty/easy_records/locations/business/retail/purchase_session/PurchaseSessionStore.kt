package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import java.util.UUID

interface PurchaseSessionStore {

  fun save(session: PurchaseSession)

  fun load(sessionId: UUID): PurchaseSession

  fun loadOrNull(sessionId: UUID): PurchaseSession?

  fun delete(sessionId: UUID)

  fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession?

  fun listOpenSessions(locationId: UUID, createdById: UUID? = null): List<PurchaseSession>
}
