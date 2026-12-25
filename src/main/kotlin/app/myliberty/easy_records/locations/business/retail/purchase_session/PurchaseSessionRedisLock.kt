package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Component
@Profile("!no-redis")
class PurchaseSessionRedisLock(
  private val redisTemplate: StringRedisTemplate,
) : PurchaseSessionLock {

  private val log = LoggerFactory.getLogger(javaClass)

  override fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT {
    val lockKey = "$LOCK_PREFIX$sessionId"
    val lockToken = UUID.randomUUID().toString()
    acquire(lockKey, lockToken)
    val renewal = scheduleRenewal(lockKey, lockToken)
    try {
      return action()
    } finally {
      renewal.cancel(false)
      try {
        release(lockKey, lockToken)
      } catch (exception: Exception) {
        log.error("Could not release the purchase session lock", exception)
      }
    }
  }

  private fun scheduleRenewal(lockKey: String, lockToken: String) =
    LOCK_RENEWAL_SCHEDULER.scheduleAtFixedRate(
      { renew(lockKey, lockToken) },
      RENEW_INTERVAL.toMillis(),
      RENEW_INTERVAL.toMillis(),
      TimeUnit.MILLISECONDS,
    )

  private fun renew(lockKey: String, lockToken: String) {
    try {
      val renewed = redisTemplate.execute(
        RENEW_SCRIPT,
        listOf(lockKey),
        lockToken,
        LOCK_EXPIRY.toMillis().toString(),
      )
      if (renewed != 1L) {
        log.error("Lost the purchase session lock while a request was still holding it")
      }
    } catch (exception: Exception) {
      log.error("Could not renew the purchase session lock", exception)
    }
  }

  private fun acquire(lockKey: String, lockToken: String) {
    val giveUpAtNanos = System.nanoTime() + WAIT_LIMIT.toNanos()
    while (redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, LOCK_EXPIRY) != true) {
      val waitedTooLong = System.nanoTime() > giveUpAtNanos
      if (waitedTooLong) {
        throw PurchaseFailure(
          PurchaseFailureCode.Session.BUSY,
          "This unsaved purchase is being updated in another tab or window. Try again in a moment."
        )
      }
      Thread.sleep(POLL_INTERVAL.toMillis())
    }
  }

  private fun release(lockKey: String, lockToken: String) {
    redisTemplate.execute(RELEASE_SCRIPT, listOf(lockKey), lockToken)
  }

  companion object {
    private const val LOCK_PREFIX = "purchase-session:lock:"
    private val LOCK_EXPIRY = Duration.ofSeconds(30)
    private val RENEW_INTERVAL = Duration.ofSeconds(10)
    private val WAIT_LIMIT = Duration.ofSeconds(5)
    private val POLL_INTERVAL = Duration.ofMillis(50)
    private val LOCK_RENEWAL_SCHEDULER = Executors.newScheduledThreadPool(4) { runnable ->
      Thread(runnable, "purchase-session-lock-renewal").apply { isDaemon = true }
    }
    private val RELEASE_SCRIPT = DefaultRedisScript(
      "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
      Long::class.java,
    )
    private val RENEW_SCRIPT = DefaultRedisScript(
      "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], ARGV[2]) else return 0 end",
      Long::class.java,
    )
  }
}
