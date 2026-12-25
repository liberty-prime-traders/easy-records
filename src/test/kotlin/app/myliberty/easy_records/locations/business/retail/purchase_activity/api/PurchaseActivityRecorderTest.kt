package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityEntity
import app.myliberty.easy_records.locations.business.retail.purchase_activity.PurchaseActivityRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import java.util.UUID

class PurchaseActivityRecorderTest {

  private val purchaseActivityRepository = mock(PurchaseActivityRepository::class.java) { invocation ->
    when (invocation.method.name) {
      "save" -> invocation.arguments.first()
      else -> null
    }
  }
  private val purchaseActivityRecorder = PurchaseActivityRecorder(purchaseActivityRepository)

  @Test
  fun `recording success attaches a purchase to earlier session rows before saving the new row`() {
    val sessionId = UUID.randomUUID()
    val purchaseId = UUID.randomUUID()
    val context = PurchaseActivityContext(sessionId = sessionId, sessionRef = 7L, purchaseId = purchaseId)

    purchaseActivityRecorder.recordSucceeded(context, PurchaseActivityAction.DRAFT_SAVED, mapOf("count" to 2))

    val orderedVerification = inOrder(purchaseActivityRepository)
    orderedVerification.verify(purchaseActivityRepository)
      .attachPurchaseToSessionRows(purchaseId, sessionId)
    val savedEntity = ArgumentCaptor.forClass(PurchaseActivityEntity::class.java)
    orderedVerification.verify(purchaseActivityRepository).save(savedEntity.capture())
    verifyNoMoreInteractions(purchaseActivityRepository)
    val entity = savedEntity.value
    assertEquals(purchaseId, entity.purchaseId)
    assertEquals(sessionId, entity.sessionId)
    assertEquals(7L, entity.sessionRef)
    assertEquals(PurchaseActivityAction.DRAFT_SAVED, entity.action)
    assertEquals(PurchaseActivityOutcome.SUCCEEDED, entity.outcome)
    assertEquals(mapOf("count" to 2), entity.details)
    assertNull(entity.failureCode)
    assertNull(entity.failureMessage)
  }

  @Test
  fun `recording success without a purchase does not attach session rows`() {
    val sessionId = UUID.randomUUID()
    val context = PurchaseActivityContext(sessionId = sessionId, sessionRef = 8L, purchaseId = null)

    purchaseActivityRecorder.recordSucceeded(context, PurchaseActivityAction.PURCHASE_STARTED)

    val savedEntity = ArgumentCaptor.forClass(PurchaseActivityEntity::class.java)
    verify(purchaseActivityRepository).save(savedEntity.capture())
    verifyNoMoreInteractions(purchaseActivityRepository)
    assertNull(savedEntity.value.purchaseId)
  }

  @Test
  fun `recording a failure stores its code and message without attaching session rows`() {
    val sessionId = UUID.randomUUID()
    val purchaseId = UUID.randomUUID()
    val context = PurchaseActivityContext(sessionId = sessionId, sessionRef = 9L, purchaseId = purchaseId)

    purchaseActivityRecorder.recordFailed(
      context = context,
      action = PurchaseActivityAction.LINE_UPDATED,
      failureCode = PurchaseFailureCode.Line.UPDATE_NOT_FOUND.code,
      failureMessage = "A line changed before the purchase was updated.",
    )

    val savedEntity = ArgumentCaptor.forClass(PurchaseActivityEntity::class.java)
    verify(purchaseActivityRepository).save(savedEntity.capture())
    verifyNoMoreInteractions(purchaseActivityRepository)
    val entity = savedEntity.value
    assertEquals(PurchaseActivityOutcome.FAILED, entity.outcome)
    assertEquals(PurchaseFailureCode.Line.UPDATE_NOT_FOUND.code, entity.failureCode)
    assertEquals("A line changed before the purchase was updated.", entity.failureMessage)
    assertNull(entity.details)
  }
}
