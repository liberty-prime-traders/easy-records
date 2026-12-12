package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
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
    loadOrNull(sessionId) ?: throw LibertyGenericException(
      "Purchase session $sessionId not found or expired"
    )

  override fun loadOrNull(sessionId: UUID): PurchaseSession? = sessions[sessionId]

  override fun delete(sessionId: UUID) {
    val removedSession = sessions.remove(sessionId) ?: return
    removedSession.purchaseId?.let { purchaseId -> byPurchase.remove(purchaseId) }
  }

  override fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession? =
    byPurchase[purchaseId]?.let { sessionId -> loadOrNull(sessionId) }

  override fun listOpenSessions(): List<PurchaseSession> = sessions.values.toList()
}
