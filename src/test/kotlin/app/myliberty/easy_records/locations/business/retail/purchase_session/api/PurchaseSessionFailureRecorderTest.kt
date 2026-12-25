package app.myliberty.easy_records.locations.business.retail.purchase_session.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityAction
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityContext
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseActivityRecorder
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionInMemoryLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionInMemoryStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.purchaseSession
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionFailureRecorderTest {

  private val purchaseSessionStore = PurchaseSessionInMemoryStore()
  private val purchaseSessionLock = PurchaseSessionInMemoryLock()
  private var allocatedSessionRefCalls = 0
  private var capturedContext: PurchaseActivityContext? = null
  private var capturedAction: PurchaseActivityAction? = null
  private var capturedFailureCode: String? = null
  private var capturedFailureMessage: String? = null
  private val purchaseActivityRecorder = mock(PurchaseActivityRecorder::class.java) { invocation ->
    when (invocation.method.name) {
      "allocateSessionRef" -> {
        allocatedSessionRefCalls++
        42L
      }
      "recordFailed" -> {
        capturedContext = invocation.getArgument(0)
        capturedAction = invocation.getArgument(1)
        capturedFailureCode = invocation.getArgument(2)
        capturedFailureMessage = invocation.getArgument(3)
        null
      }
      else -> null
    }
  }
  private val failureRecorder = PurchaseSessionFailureRecorder(
    purchaseSessionStore,
    purchaseActivityRecorder,
    purchaseSessionLock,
  )

  @Test
  fun `a failure on a session with a sessionRef records it without rewriting the session`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      sessionRef = 7L,
    )
    purchaseSessionStore.save(session)

    failureRecorder.record(
      session.sessionId,
      PurchaseActivityAction.LINE_UPDATED,
      PurchaseFailureCode.Line.DUPLICATE_PRODUCT,
      "A purchase can have only one line for each product.",
    )

    assertEquals(7L, purchaseSessionStore.load(session.sessionId).sessionRef)
    assertEquals(0, allocatedSessionRefCalls)
    assertEquals(session.sessionId, capturedContext?.sessionId)
    assertEquals(7L, capturedContext?.sessionRef)
    assertEquals(PurchaseActivityAction.LINE_UPDATED, capturedAction)
    assertEquals("LIN03", capturedFailureCode)
    assertEquals("A purchase can have only one line for each product.", capturedFailureMessage)
  }

  @Test
  fun `a failure on a session without a sessionRef allocates and stores one`() {
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      sessionRef = null,
    )
    purchaseSessionStore.save(session)

    failureRecorder.record(
      session.sessionId,
      PurchaseActivityAction.LINE_UPDATED,
      PurchaseFailureCode.Line.DUPLICATE_PRODUCT,
      "A purchase can have only one line for each product.",
    )

    assertEquals(1, allocatedSessionRefCalls)
    assertEquals(42L, purchaseSessionStore.load(session.sessionId).sessionRef)
    assertEquals(42L, capturedContext?.sessionRef)
  }

  @Test
  fun `an unreadable body caused by a purchase failure records that typed code and message`() {
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId())
    purchaseSessionStore.save(session)
    val failure = PurchaseFailure(PurchaseFailureCode.Request.IDENTITY_INVALID, "A line needs an identity.")

    failureRecorder.recordUnreadableRequest(
      session.sessionId,
      PurchaseActivityAction.LINE_UPDATED,
      IllegalArgumentException("bad body", failure),
    )

    assertEquals(PurchaseActivityAction.LINE_UPDATED, capturedAction)
    assertEquals("REQ03", capturedFailureCode)
    assertEquals("A line needs an identity.", capturedFailureMessage)
  }

  @Test
  fun `an unreadable body caused by a business refusal records the invalid body code and refusal message`() {
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId())
    purchaseSessionStore.save(session)

    failureRecorder.recordUnreadableRequest(
      session.sessionId,
      PurchaseActivityAction.HEADER_UPDATED,
      IllegalArgumentException("bad body", LibertyGenericException("Choose a supplier.")),
    )

    assertEquals(PurchaseActivityAction.HEADER_UPDATED, capturedAction)
    assertEquals("REQ04", capturedFailureCode)
    assertEquals("Choose a supplier.", capturedFailureMessage)
  }

  @Test
  fun `an unreadable body with no business cause records the generic message`() {
    val session = purchaseSession(locationId = SessionContextProvider.getLocationId())
    purchaseSessionStore.save(session)

    failureRecorder.recordUnreadableRequest(
      session.sessionId,
      PurchaseActivityAction.LINE_UPDATED,
      IllegalArgumentException("malformed json"),
    )

    assertEquals("REQ04", capturedFailureCode)
    assertEquals(
      "The purchase details could not be read. Refresh the page and try again.",
      capturedFailureMessage,
    )
  }

  @Test
  fun `a failure for a session at another location records nothing`() {
    val session = purchaseSession(locationId = UUID.randomUUID())
    purchaseSessionStore.save(session)

    failureRecorder.record(
      session.sessionId,
      PurchaseActivityAction.LINE_UPDATED,
      PurchaseFailureCode.Line.DUPLICATE_PRODUCT,
      "A purchase can have only one line for each product.",
    )

    assertNull(capturedFailureCode)
    assertEquals(0, allocatedSessionRefCalls)
  }
}
