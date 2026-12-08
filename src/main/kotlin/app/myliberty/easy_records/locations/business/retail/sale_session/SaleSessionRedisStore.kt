package app.myliberty.easy_records.locations.business.retail.sale_session

import com.fasterxml.jackson.databind.ObjectMapper
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Duration
import java.util.UUID

@Component
class SaleSessionRedisStore(
    private val redisTemplate: StringRedisTemplate,
    private val objectMapper: ObjectMapper,
) : SaleSessionStore {

    private val ttlSeconds: Long = 7200
    private val log = LoggerFactory.getLogger(javaClass)

    override fun save(session: SaleSession) {
        val key = sessionKey(session.sessionId)
        val json = objectMapper.writeValueAsString(session)
        val ttl = Duration.ofSeconds(ttlSeconds)
        val sessionIdText = session.sessionId.toString()
        runAfterCommit(failureBlocksCaller = true) {
            redisTemplate.opsForValue().set(key, json, ttl)
            session.saleId?.let { saleId ->
                redisTemplate.opsForValue().set(bySaleKey(saleId), sessionIdText, ttl)
            }
            redisTemplate.opsForSet().add(OPEN_INDEX_KEY, sessionIdText)
            redisTemplate.expire(OPEN_INDEX_KEY, ttl)
        }
    }

    override fun load(sessionId: UUID): SaleSession =
        loadOrNull(sessionId) ?: throw SaleFailure(
            SaleFailureCode.Session.NOT_FOUND,
            "Sale session $sessionId not found or expired"
        )

    override fun loadOrNull(sessionId: UUID): SaleSession? {
        val json = redisTemplate.opsForValue().get(sessionKey(sessionId)) ?: return null
        return objectMapper.readValue(json, SaleSession::class.java)
    }

    override fun delete(sessionId: UUID) {
        val existing = loadOrNull(sessionId)
        runAfterCommit(failureBlocksCaller = false) {
            redisTemplate.delete(sessionKey(sessionId))
            redisTemplate.opsForSet().remove(OPEN_INDEX_KEY, sessionId.toString())
            existing?.saleId?.let { redisTemplate.delete(bySaleKey(it)) }
        }
    }

    override fun findOpenSessionForSale(saleId: UUID): SaleSession? {
        val sessionIdText = redisTemplate.opsForValue().get(bySaleKey(saleId)) ?: return null
        return loadOrNull(UUID.fromString(sessionIdText))
    }

    override fun listOpenSessions(): List<SaleSession> {
        val ids = redisTemplate.opsForSet().members(OPEN_INDEX_KEY) ?: return emptyList()
        return ids.mapNotNull { loadOrNull(UUID.fromString(it)) }
    }

    // The database commit is the point of no return, so Redis is written after it: a rolled-back request never
    // reaches the store. A failed save is then reported with the database changes already committed; a failed
    // delete is only logged because the session expires by itself. Never call this from inside an afterCommit
    // callback: a synchronization registered there is dropped, so write through a caller that is not past the commit.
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
                        log.warn("Could not update the sale session store after the commit", exception)
                        return
                    }
                    log.error("Could not save the sale session after the commit", exception)
                    throw SaleFailure(
                        SaleFailureCode.Session.STORE_NOT_UPDATED,
                        "The changes were saved, but the session could not be updated. " +
                            "Refresh the page and reopen the sale from the sales grid."
                    )
                }
            }
        })
    }

    private fun sessionKey(sessionId: UUID) = "$SESSION_PREFIX$sessionId"
    private fun bySaleKey(saleId: UUID) = "$BY_SALE_PREFIX$saleId"

    companion object {
        private const val SESSION_PREFIX = "sale-session:"
        private const val BY_SALE_PREFIX = "sale-session:by-sale:"
        private const val OPEN_INDEX_KEY = "sale-session:open"
    }
}
