package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionDraftRecoveryTest {

  private val activityLog = mock(PurchaseActivityLog::class.java)
  private val loader = mock(PurchaseSessionLoader::class.java)
  private val recovery = PurchaseSessionDraftRecovery(activityLog, loader)

  @Test
  fun `a session whose draft was committed before a store failure is rebuilt from that draft`() {
    val savedPurchaseId = UUID.randomUUID()
    val original = purchaseSession(sessionRef = 42L).copy(
      createdById = UUID.randomUUID(),
      createdAt = OffsetDateTime.parse("2026-12-01T08:00:00Z"),
    )
    val loaded = purchaseSession(
      sessionId = original.sessionId,
      purchaseId = savedPurchaseId,
      referenceNumber = "PO-0042",
      lines = listOf(
        purchaseSessionLine(identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()))
      ),
    )
    `when`(activityLog.draftPurchaseIdOfSession(original.sessionId)).thenReturn(savedPurchaseId)
    `when`(loader.loadFromDraft(original.sessionId, savedPurchaseId)).thenReturn(loaded)

    val recovered = recovery.recoverIfAlreadySaved(original)

    assertEquals(savedPurchaseId, recovered.purchaseId)
    assertEquals("PO-0042", recovered.referenceNumber)
    assertEquals(original.createdById, recovered.createdById)
    assertEquals(original.createdAt, recovered.createdAt)
    assertEquals(original.sessionRef, recovered.sessionRef)
  }

  @Test
  fun `a session with no saved draft activity is returned unchanged`() {
    val session = purchaseSession(sessionRef = null)

    val recovered = recovery.recoverIfAlreadySaved(session)

    assertSame(session, recovered)
  }

  @Test
  fun `a linked session remains unchanged during recovery`() {
    val session = purchaseSession(purchaseId = UUID.randomUUID())

    assertSame(session, recovery.recoverIfAlreadySaved(session))
  }

  @Test
  fun `a linked session whose order already committed is refused`() {
    val session = purchaseSession(purchaseId = UUID.randomUUID())
    `when`(activityLog.orderedPurchaseIdOfSession(session.sessionId)).thenReturn(UUID.randomUUID())

    val refusal = assertThrows(LibertyGenericException::class.java) {
      recovery.guardNotAlreadyOrdered(session)
    }

    assertEquals(
      "This purchase was already ordered. Refresh the Purchases list to see it.",
      refusal.message,
    )
  }

  @Test
  fun `placing an order again from a session whose order already committed is refused`() {
    val session = purchaseSession(purchaseId = null)
    val orderedPurchaseId = UUID.randomUUID()
    `when`(activityLog.orderedPurchaseIdOfSession(session.sessionId)).thenReturn(orderedPurchaseId)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      recovery.guardNotAlreadyOrdered(session)
    }

    assertEquals(
      "This purchase was already ordered. Refresh the Purchases list to see it.",
      refusal.message,
    )
  }

  @Test
  fun `a new session without ordered activity passes the order guard`() {
    val session = purchaseSession()
    `when`(activityLog.orderedPurchaseIdOfSession(session.sessionId)).thenReturn(null)

    recovery.guardNotAlreadyOrdered(session)
  }
}
