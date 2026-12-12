package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Duration
import java.util.UUID

@Component
@Profile("!no-redis")
class PurchaseSessionRedisStore(
  private val redisTemplate: StringRedisTemplate,
  private val objectMapper: ObjectMapper,
) : PurchaseSessionStore {

  private val log = LoggerFactory.getLogger(javaClass)

  override fun save(session: PurchaseSession) {
    val key = sessionKey(session.sessionId)
    val json = objectMapper.writeValueAsString(session)
    val ttl = Duration.ofSeconds(TTL_SECONDS)
    val sessionIdText = session.sessionId.toString()
    runAfterCommit(failureBlocksCaller = true) {
      redisTemplate.opsForValue().set(key, json, ttl)
      session.purchaseId?.let { purchaseId ->
        redisTemplate.opsForValue().set(byPurchaseKey(purchaseId), sessionIdText, ttl)
      }
      redisTemplate.opsForSet().add(OPEN_INDEX_KEY, sessionIdText)
      redisTemplate.expire(OPEN_INDEX_KEY, ttl)
    }
  }

  override fun load(sessionId: UUID): PurchaseSession =
    loadOrNull(sessionId) ?: throw LibertyGenericException(
      "Purchase session $sessionId not found or expired"
    )

  override fun loadOrNull(sessionId: UUID): PurchaseSession? {
    val json = redisTemplate.opsForValue().get(sessionKey(sessionId)) ?: return null
    return objectMapper.readValue(json, PurchaseSession::class.java)
  }

  override fun delete(sessionId: UUID) {
    val existing = loadOrNull(sessionId)
    runAfterCommit(failureBlocksCaller = false) {
      redisTemplate.delete(sessionKey(sessionId))
      redisTemplate.opsForSet().remove(OPEN_INDEX_KEY, sessionId.toString())
      existing?.purchaseId?.let { purchaseId -> redisTemplate.delete(byPurchaseKey(purchaseId)) }
    }
  }

  override fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession? {
    val sessionIdText = redisTemplate.opsForValue().get(byPurchaseKey(purchaseId)) ?: return null
    return loadOrNull(UUID.fromString(sessionIdText))
  }

  override fun listOpenSessions(): List<PurchaseSession> {
    val sessionIds = redisTemplate.opsForSet().members(OPEN_INDEX_KEY) ?: return emptyList()
    return sessionIds.mapNotNull { sessionId -> loadOrNull(UUID.fromString(sessionId)) }
  }

  // The database commit is the point of no return, so Redis is written after it: a rolled-back request never
  // reaches the store. A failed save is then reported with the database changes already committed; a failed
  // delete is only logged because the session expires by itself.
  private fun runAfterCommit(failureBlocksCaller: Boolean, redisWrite: () -> Unit) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      redisWrite()
      return
    }
    TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
      override fun afterCommit() {
        try {
          redisWrite()
        } catch (exception: Exception) {
          if (!failureBlocksCaller) {
            log.warn("Could not update the purchase session store after the commit", exception)
            return
          }
          log.error("Could not save the purchase session after the commit", exception)
          throw LibertyGenericException(
            "The changes were saved, but the session could not be updated. " +
              "Refresh the page and reopen the purchase from the purchases grid."
          )
        }
      }
    })
  }

  private fun sessionKey(sessionId: UUID) = "$SESSION_PREFIX$sessionId"

  private fun byPurchaseKey(purchaseId: UUID) = "$BY_PURCHASE_PREFIX$purchaseId"

  companion object {
    const val SESSION_PREFIX = "purchase-session:"
    private const val BY_PURCHASE_PREFIX = "purchase-session:by-purchase:"
    private const val OPEN_INDEX_KEY = "purchase-session:open"
    private const val TTL_SECONDS = 7200L
  }
}
