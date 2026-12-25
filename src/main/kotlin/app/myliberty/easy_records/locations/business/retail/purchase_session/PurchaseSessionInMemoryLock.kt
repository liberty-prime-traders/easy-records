package app.myliberty.easy_records.locations.business.retail.purchase_session

import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock

@Component
@Profile("no-redis")
class PurchaseSessionInMemoryLock : PurchaseSessionLock {

  private val locksBySessionId = ConcurrentHashMap<UUID, ReentrantLock>()

  override fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT {
    val sessionLock = locksBySessionId.computeIfAbsent(sessionId) { ReentrantLock() }
    sessionLock.lock()
    try {
      return action()
    } finally {
      sessionLock.unlock()
    }
  }
}
