package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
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
    val purchaseIdText = session.purchaseId?.toString().orEmpty()
    val purchaseLinkKey = byPurchaseKey(session.purchaseId ?: session.sessionId)
    redisTemplate.execute(
      SAVE_SCRIPT,
      listOf(
        sessionKey(session.sessionId),
        purchaseLinkKey,
        locationIndexKey(session.locationId),
        userIndexKey(session.locationId, session.createdById),
      ),
      objectMapper.writeValueAsString(session),
      TTL_SECONDS.toString(),
      purchaseIdText,
      sessionIdText,
    )
  }

  override fun load(sessionId: UUID): PurchaseSession =
    loadOrNull(sessionId) ?: throw PurchaseFailure(
      PurchaseFailureCode.Session.NOT_FOUND,
      "This unsaved purchase expired or was already completed. Start a new one."
    )

  override fun loadOrNull(sessionId: UUID): PurchaseSession? {
    val sessionJson = redisTemplate.opsForValue().get(sessionKey(sessionId))
    return readSessionOrNull(sessionJson, sessionId)
  }

  override fun delete(sessionId: UUID) {
    val existing = loadOrNull(sessionId)
    val sessionIdText = sessionId.toString()
    val purchaseIdText = existing?.purchaseId?.toString().orEmpty()
    val purchaseLinkKey = byPurchaseKey(existing?.purchaseId ?: sessionId)
    val locationIndexKey = existing?.let { locationIndexKey(it.locationId) } ?: sessionKey(sessionId)
    val userIndexKey = existing?.let { userIndexKey(it.locationId, it.createdById) } ?: sessionKey(sessionId)
    redisTemplate.execute(
      DELETE_SCRIPT,
      listOf(sessionKey(sessionId), purchaseLinkKey, locationIndexKey, userIndexKey),
      sessionIdText,
      purchaseIdText,
      existing?.locationId?.toString().orEmpty(),
      existing?.createdById?.toString().orEmpty(),
    )
  }

  override fun findOpenSessionForPurchase(purchaseId: UUID): PurchaseSession? {
    val sessionIdText = redisTemplate.opsForValue().get(byPurchaseKey(purchaseId)) ?: return null
    val sessionId = runCatching { UUID.fromString(sessionIdText) }.getOrNull()
    val session = sessionId?.let { loadOrNull(it) }
    if (session?.purchaseId == purchaseId) return session
    redisTemplate.delete(byPurchaseKey(purchaseId))
    return null
  }

  override fun listOpenSessions(locationId: UUID, createdById: UUID?): List<PurchaseSession> {
    val indexKey = if (createdById == null) {
      locationIndexKey(locationId)
    } else {
      userIndexKey(locationId, createdById)
    }
    val sessionIdTexts = redisTemplate.opsForSet().members(indexKey) ?: return emptyList()
    val parsedSessionIds = sessionIdTexts.map { sessionIdText ->
      sessionIdText to runCatching { UUID.fromString(sessionIdText) }.getOrNull()
    }
    val invalidSessionIdTexts = parsedSessionIds
      .filter { (_, sessionId) -> sessionId == null }
      .map { (sessionIdText, _) -> sessionIdText }
    if (invalidSessionIdTexts.isNotEmpty()) {
      redisTemplate.opsForSet().remove(indexKey, *invalidSessionIdTexts.toTypedArray())
    }
    val validSessionIds = parsedSessionIds.mapNotNull { (sessionIdText, sessionId) ->
      sessionId?.let { validSessionId -> sessionIdText to validSessionId }
    }
    if (validSessionIds.isEmpty()) return emptyList()
    val sessionKeys = validSessionIds.map { (_, sessionId) -> sessionKey(sessionId) }
    val sessionJsons = redisTemplate.opsForValue().multiGet(sessionKeys) ?: return emptyList()
    return validSessionIds.mapIndexedNotNull { index, (sessionIdText, sessionId) ->
      val session = readSessionOrNull(sessionJsons.getOrNull(index), sessionId)
      val belongsToIndex = session != null && matchesOpenSessionIndex(session, locationId, createdById)
      if (!belongsToIndex) {
        redisTemplate.opsForSet().remove(indexKey, sessionIdText)
        return@mapIndexedNotNull null
      }
      session
    }
  }

  private fun readSessionOrNull(sessionJson: String?, sessionId: UUID): PurchaseSession? {
    if (sessionJson == null) return null
    return try {
      objectMapper.readValue(sessionJson, PurchaseSession::class.java)
    } catch (exception: JsonProcessingException) {
      log.warn("Removing unreadable purchase session $sessionId from the store", exception)
      redisTemplate.delete(sessionKey(sessionId))
      null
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
    private val SAVE_SCRIPT = DefaultRedisScript(
      """
      redis.call('set', KEYS[1], ARGV[1], 'ex', ARGV[2])
      if ARGV[3] ~= '' then
        redis.call('set', KEYS[2], ARGV[4], 'ex', ARGV[2])
      end
      redis.call('sadd', KEYS[3], ARGV[4])
      redis.call('expire', KEYS[3], ARGV[2])
      redis.call('sadd', KEYS[4], ARGV[4])
      redis.call('expire', KEYS[4], ARGV[2])
      return 1
      """.trimIndent(),
      Long::class.java,
    )
    private val DELETE_SCRIPT = DefaultRedisScript(
      """
      local deleted = redis.call('del', KEYS[1])
      if ARGV[2] ~= '' then
        redis.call('del', KEYS[2])
      end
      if ARGV[3] ~= '' and ARGV[4] ~= '' then
        redis.call('srem', KEYS[3], ARGV[1])
        redis.call('srem', KEYS[4], ARGV[1])
      end
      return deleted
      """.trimIndent(),
      Long::class.java,
    )
  }
}
