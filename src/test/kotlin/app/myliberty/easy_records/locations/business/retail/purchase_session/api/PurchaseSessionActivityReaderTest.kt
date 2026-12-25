package app.myliberty.easy_records.locations.business.retail.purchase_session.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityEntry
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityLog
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityOutcome
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.purchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.purchaseSessionLine
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionActivityReaderTest {

  private val purchaseSessionStore = mock(PurchaseSessionStore::class.java)
  private val purchaseSessionValidator = mock(PurchaseSessionValidator::class.java)
  private val purchaseActivityLog = mock(PurchaseActivityLog::class.java)
  private val reader = PurchaseSessionActivityReader(
    purchaseSessionStore,
    purchaseSessionValidator,
    purchaseActivityLog,
  )

  @Test
  fun `an existing session reads activity for itself and its linked purchase`() {
    val purchaseId = UUID.randomUUID()
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      purchaseId = purchaseId,
      lines = listOf(purchaseSessionLine()),
    )
    val entries = listOf(activityEntry())
    `when`(purchaseSessionStore.loadOrNull(session.sessionId)).thenReturn(session)
    `when`(purchaseActivityLog.entriesFor(session.sessionId, purchaseId, PurchaseActivityLog.DEFAULT_LIMIT))
      .thenReturn(entries)

    val result = reader.activityFor(session.sessionId)

    assertEquals(entries, result)
    verify(purchaseSessionValidator).guardLocation(session)
  }

  @Test
  fun `an expired session still returns its recorded activity`() {
    val sessionId = UUID.randomUUID()
    val entries = listOf(activityEntry())
    `when`(purchaseActivityLog.entriesFor(sessionId, null, PurchaseActivityLog.DEFAULT_LIMIT))
      .thenReturn(entries)

    val result = reader.activityFor(sessionId)

    assertEquals(entries, result)
    verifyNoInteractions(purchaseSessionValidator)
  }

  @Test
  fun `an unknown session with no activity is refused as not found`() {
    val sessionId = UUID.randomUUID()
    `when`(purchaseActivityLog.entriesFor(sessionId, null, PurchaseActivityLog.DEFAULT_LIMIT))
      .thenReturn(emptyList())

    val refusal = assertThrows(PurchaseFailure::class.java) {
      reader.activityFor(sessionId)
    }

    assertEquals(PurchaseFailureCode.Session.NOT_FOUND, refusal.code)
    assertEquals("This unsaved purchase expired or was already completed. Start a new one.", refusal.message)
    verifyNoInteractions(purchaseSessionValidator)
  }

  private fun activityEntry() = PurchaseActivityEntry(
    id = UUID.randomUUID(),
    action = PurchaseActivityAction.PURCHASE_STARTED,
    outcome = PurchaseActivityOutcome.SUCCEEDED,
    failureCode = null,
    failureMessage = null,
    details = null,
    createdOn = OffsetDateTime.parse("2026-12-12T09:00:00Z"),
    createdById = UUID.randomUUID(),
    createdByName = "Test User",
  )
}
