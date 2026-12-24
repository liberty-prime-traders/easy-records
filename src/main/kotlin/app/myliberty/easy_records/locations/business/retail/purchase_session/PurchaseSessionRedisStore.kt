package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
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
    val sessionIdText = session.sessionId.toString()
    val expiry = Duration.ofSeconds(TTL_SECONDS)
    redisTemplate.opsForValue().set(sessionKey(session.sessionId), objectMapper.writeValueAsString(session), expiry)
    session.purchaseId?.let { purchaseId ->
      redisTemplate.opsForValue().set(byPurchaseKey(purchaseId), sessionIdText, expiry)
    }
    val locationIndexKey = locationIndexKey(session.locationId)
    redisTemplate.opsForSet().add(locationIndexKey, sessionIdText)
    redisTemplate.expire(locationIndexKey, expiry)
    val userIndexKey = userIndexKey(session.locationId, session.createdById)
    redisTemplate.opsForSet().add(userIndexKey, sessionIdText)
    redisTemplate.expire(userIndexKey, expiry)
  }

  override fun load(sessionId: UUID): PurchaseSession =
    loadOrNull(sessionId) ?: throw PurchaseFailure(
      PurchaseFailureCode.Session.NOT_FOUND,
      "This unsaved purchase expired or was already completed. Start a new one."
    )

  override fun loadOrNull(sessionId: UUID): PurchaseSession? {
    val sessionJson = redisTemplate.opsForValue().get(sessionKey(sessionId)) ?: return null
    return objectMapper.readValue(sessionJson, PurchaseSession::class.java)
  }

  override fun delete(sessionId: UUID) {
    try {
      val existing = loadOrNull(sessionId)
      redisTemplate.delete(sessionKey(sessionId))
      if (existing != null) {
        val sessionIdText = sessionId.toString()
        redisTemplate.opsForSet().remove(locationIndexKey(existing.locationId), sessionIdText)
        redisTemplate.opsForSet().remove(userIndexKey(existing.locationId, existing.createdById), sessionIdText)
        existing.purchaseId?.let { purchaseId -> redisTemplate.delete(byPurchaseKey(purchaseId)) }
      }
    } catch (exception: Exception) {
      log.warn("Could not remove the purchase session from the store", exception)
    }
  }

  override fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession? {
    val sessionIdText = redisTemplate.opsForValue().get(byPurchaseKey(purchaseId)) ?: return null
    return loadOrNull(UUID.fromString(sessionIdText))
  }

  override fun listOpenSessions(locationId: UUID, createdById: UUID?): List<PurchaseSession> {
    val indexKey = if (createdById == null) {
      locationIndexKey(locationId)
    } else {
      userIndexKey(locationId, createdById)
    }
    val sessionIds = redisTemplate.opsForSet().members(indexKey) ?: return emptyList()
    return sessionIds.mapNotNull { sessionIdText ->
      val sessionId = runCatching { UUID.fromString(sessionIdText) }.getOrNull()
      if (sessionId == null) {
        redisTemplate.opsForSet().remove(indexKey, sessionIdText)
        return@mapNotNull null
      }
      val session = loadOrNull(sessionId)
      val belongsToIndex = session != null && matchesOpenSessionIndex(session, locationId, createdById)
      if (!belongsToIndex) {
        redisTemplate.opsForSet().remove(indexKey, sessionIdText)
        return@mapNotNull null
      }
      session
    }
  }

  private fun matchesOpenSessionIndex(session: PurchaseSession, locationId: UUID, createdById: UUID?): Boolean {
    val atLocation = session.locationId == locationId
    val matchesCreator = createdById == null || session.createdById == createdById
    return atLocation && matchesCreator
  }

  private fun sessionKey(sessionId: UUID) = "$SESSION_PREFIX$sessionId"

  private fun byPurchaseKey(purchaseId: UUID) = "$BY_PURCHASE_PREFIX$purchaseId"

  private fun locationIndexKey(locationId: UUID) = "$OPEN_INDEX_PREFIX$locationId"

  private fun userIndexKey(locationId: UUID, createdById: UUID) =
    "$OPEN_INDEX_PREFIX$locationId:user:$createdById"

  companion object {
    const val SESSION_PREFIX = "purchase-session:"
    private const val BY_PURCHASE_PREFIX = "purchase-session:by-purchase:"
    private const val OPEN_INDEX_PREFIX = "purchase-session:open:"
    private const val TTL_SECONDS = 7200L
  }
}
