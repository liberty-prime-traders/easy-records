package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

class PurchaseDraftDriftGuardTest {

  private val purchaseDraftSnapshotFetcher = mock(PurchaseDraftSnapshotFetcher::class.java)
  private val guard = PurchaseDraftDriftGuard(purchaseDraftSnapshotFetcher)

  private val purchaseId = UUID.randomUUID()
  private val lineId = UUID.randomUUID()
  private val productId = UUID.randomUUID()
  private val unitId = UUID.randomUUID()
  private val orderedById = UUID.randomUUID()
  private val dateOrdered = OffsetDateTime.parse("2026-12-12T10:00:00.123456Z")

  private fun linkedSession() = purchaseSession(
    purchaseId = purchaseId,
    referenceNumber = "PO-0042",
    header = purchaseSessionHeader(
      notes = "Call before delivery",
      dateOrdered = dateOrdered,
      orderedById = orderedById,
      orderedByName = "Ordered By",
    ),
    lines = listOf(
      purchaseSessionLine(
        identity = PurchaseSessionLineIdentity.persisted(lineId),
        locationProductId = productId,
        baseUnitId = unitId,
        quantityOrdered = "2",
        unitId = unitId,
        unitCost = "10.00",
      )
    ),
  ).let { session -> session.copy(purchaseSignature = PurchaseDraftSignature.of(session)) }

  private fun matchingSnapshot() = purchaseDraftSnapshot(
    purchaseId = purchaseId,
    notes = "Call before delivery",
    dateOrdered = dateOrdered.withOffsetSameInstant(ZoneOffset.ofHours(2)),
    orderedById = orderedById,
    lines = listOf(
      purchaseDraftLineSnapshot(
        id = lineId,
        locationProductId = productId,
        quantityOrdered = "2.0000",
        unitId = unitId,
        unitCost = "10.0000",
      )
    ),
  )

  @Test
  fun `an unchanged draft is allowed even when decimals and timestamp offsets differ in representation`() {
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(matchingSnapshot())

    assertDoesNotThrow { guard.guardUnchanged(linkedSession()) }
  }

  @Test
  fun `a header change outside the session is refused`() {
    val changed = matchingSnapshot().copy(notes = "Someone else changed this")
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(changed)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      guard.guardUnchanged(linkedSession())
    }

    assertEquals(
      "Purchase PO-0042 was changed outside this session. Refresh the page and reopen the purchase before saving.",
      refusal.message,
    )
  }

  @Test
  fun `a line change outside the session is refused`() {
    val changed = matchingSnapshot().copy(
      lines = listOf(
        purchaseDraftLineSnapshot(
          id = lineId,
          locationProductId = productId,
          quantityOrdered = "3.0000",
          unitId = unitId,
          unitCost = "10.0000",
        )
      )
    )
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(changed)

    assertThrows(LibertyGenericException::class.java) {
      guard.guardUnchanged(linkedSession())
    }
  }

  @Test
  fun `a status change outside the session is refused`() {
    val changed = matchingSnapshot().copy(purchaseStatus = PurchaseStatus.ORDERED)
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(changed)

    assertThrows(LibertyGenericException::class.java) {
      guard.guardUnchanged(linkedSession())
    }
  }

  @Test
  fun `a new session is not checked against a draft`() {
    guard.guardUnchanged(purchaseSession(lines = listOf(purchaseSessionLine())))

    verifyNoInteractions(purchaseDraftSnapshotFetcher)
  }

  @Test
  fun `a linked session stored without a signature is not checked`() {
    val legacySession = purchaseSession(purchaseId = purchaseId, lines = listOf(purchaseSessionLine()))

    guard.guardUnchanged(legacySession)

    verifyNoInteractions(purchaseDraftSnapshotFetcher)
  }
}
