package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import org.springframework.context.annotation.Profile
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

@Component
@Profile("!no-redis")
class SaleSessionRedisLock(
    private val redisTemplate: StringRedisTemplate,
) : SaleSessionLock {

    override fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT {
        val lockKey = "$LOCK_PREFIX$sessionId"
        val lockToken = UUID.randomUUID().toString()
        acquire(lockKey, lockToken)
        try {
            return action()
        } finally {
            release(lockKey, lockToken)
        }
    }

    private fun acquire(lockKey: String, lockToken: String) {
        val giveUpAtNanos = System.nanoTime() + WAIT_LIMIT.toNanos()
        while (redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, LOCK_EXPIRY) != true) {
            val waitedTooLong = System.nanoTime() > giveUpAtNanos
            if (waitedTooLong) {
                throw SaleFailure(
                    SaleFailureCode.Session.BUSY,
                    "The sale session is busy with another request; try again"
                )
            }
            Thread.sleep(POLL_INTERVAL.toMillis())
        }
    }

    // Deletes only a lock this request still owns; an expired lock may already belong to someone else.
    private fun release(lockKey: String, lockToken: String) {
        redisTemplate.execute(RELEASE_SCRIPT, listOf(lockKey), lockToken)
    }

    companion object {
        private const val LOCK_PREFIX = "sale-session:lock:"
        private val LOCK_EXPIRY = Duration.ofSeconds(30)
        private val WAIT_LIMIT = Duration.ofSeconds(5)
        private val POLL_INTERVAL = Duration.ofMillis(50)
        private val RELEASE_SCRIPT = DefaultRedisScript(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long::class.java,
        )
    }
}
