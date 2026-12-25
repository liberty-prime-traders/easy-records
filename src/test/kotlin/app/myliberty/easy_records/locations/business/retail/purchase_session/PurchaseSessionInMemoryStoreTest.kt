package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionInMemoryStoreTest {

  private val purchaseSessionStore = PurchaseSessionInMemoryStore()

  @Test
  fun `loading a session that was never saved is refused with its id, loadOrNull returns nothing`() {
    val unknownSessionId = UUID.randomUUID()

    val refusal = assertThrows(LibertyGenericException::class.java) {
      purchaseSessionStore.load(unknownSessionId)
    }

    assertEquals(
      "This unsaved purchase expired or was already completed. Start a new one.",
      refusal.message,
    )
    assertNull(purchaseSessionStore.loadOrNull(unknownSessionId))
  }

  @Test
  fun `a saved session is found by id and by its draft, and is listed as open`() {
    val purchaseId = UUID.randomUUID()
    val session = purchaseSession(purchaseId = purchaseId)
    purchaseSessionStore.save(session)

    assertEquals(session, purchaseSessionStore.load(session.sessionId))
    assertEquals(session, purchaseSessionStore.findOpenSessionForPurchase(purchaseId))
    assertEquals(listOf(session), purchaseSessionStore.listOpenSessions(session.locationId))
  }

  @Test
  fun `an unsaved session is not found by a draft id but is still listed as open`() {
    val session = purchaseSession()
    purchaseSessionStore.save(session)

    assertNull(purchaseSessionStore.findOpenSessionForPurchase(UUID.randomUUID()))
    assertEquals(listOf(session), purchaseSessionStore.listOpenSessions(session.locationId))
  }

  @Test
  fun `open sessions are filtered by location and creator`() {
    val session = purchaseSession()
    purchaseSessionStore.save(session)

    assertEquals(
      listOf(session),
      purchaseSessionStore.listOpenSessions(session.locationId, session.createdById),
    )
    assertTrue(purchaseSessionStore.listOpenSessions(UUID.randomUUID()).isEmpty())
    assertTrue(purchaseSessionStore.listOpenSessions(session.locationId, UUID.randomUUID()).isEmpty())
  }

  @Test
  fun `deleting a session removes it from the id, draft, and open lookups`() {
    val purchaseId = UUID.randomUUID()
    val session = purchaseSession(purchaseId = purchaseId)
    purchaseSessionStore.save(session)

    purchaseSessionStore.delete(session.sessionId)

    assertNull(purchaseSessionStore.loadOrNull(session.sessionId))
    assertNull(purchaseSessionStore.findOpenSessionForPurchase(purchaseId))
    assertTrue(purchaseSessionStore.listOpenSessions(session.locationId).isEmpty())
  }

  @Test
  fun `deleting a session that was never saved is harmless`() {
    purchaseSessionStore.delete(UUID.randomUUID())

    assertTrue(purchaseSessionStore.listOpenSessions(testLocationId).isEmpty())
  }

  @Test
  fun `saving a session again replaces the stored copy`() {
    val session = purchaseSession()
    purchaseSessionStore.save(session)
    val changedHeader = session.header.copy(notes = "Changed")

    purchaseSessionStore.save(session.copy(header = changedHeader))

    assertEquals("Changed", purchaseSessionStore.load(session.sessionId).header.notes)
    assertEquals(1, purchaseSessionStore.listOpenSessions(session.locationId).size)
  }
}
