package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Component
@Profile("no-redis")
class PurchaseSessionInMemoryStore : PurchaseSessionStore {

  private val sessions = ConcurrentHashMap<UUID, PurchaseSession>()
  private val byPurchase = ConcurrentHashMap<UUID, UUID>()

  override fun save(session: PurchaseSession) {
    sessions[session.sessionId] = session
    session.purchaseId?.let { purchaseId -> byPurchase[purchaseId] = session.sessionId }
  }

  override fun load(sessionId: UUID): PurchaseSession =
    loadOrNull(sessionId) ?: throw PurchaseFailure(
      PurchaseFailureCode.Session.NOT_FOUND,
      "This unsaved purchase expired or was already completed. Start a new one."
    )

  override fun loadOrNull(sessionId: UUID): PurchaseSession? = sessions[sessionId]

  override fun delete(sessionId: UUID) {
    val removedSession = sessions.remove(sessionId) ?: return
    removedSession.purchaseId?.let { purchaseId -> byPurchase.remove(purchaseId) }
  }

  override fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession? =
    byPurchase[purchaseId]?.let { sessionId -> loadOrNull(sessionId) }

  override fun listOpenSessions(locationId: UUID, createdById: UUID?): List<PurchaseSession> =
    sessions.values.filter { session -> matchesOpenSessionIndex(session, locationId, createdById) }

  private fun matchesOpenSessionIndex(session: PurchaseSession, locationId: UUID, createdById: UUID?): Boolean {
    val atLocation = session.locationId == locationId
    val matchesCreator = createdById == null || session.createdById == createdById
    return atLocation && matchesCreator
  }
}
