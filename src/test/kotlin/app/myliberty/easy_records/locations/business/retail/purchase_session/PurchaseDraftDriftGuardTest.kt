package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftLineStateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftStateDto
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
import java.math.BigDecimal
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

  private fun matchingState() = PurchaseDraftStateDto(
    supplierId = testSupplierId,
    purchaseStatus = PurchaseStatus.DRAFT,
    notes = "Call before delivery",
    dateOrdered = dateOrdered.withOffsetSameInstant(ZoneOffset.ofHours(2)),
    orderedById = orderedById,
    lines = listOf(
      PurchaseDraftLineStateDto(
        id = lineId,
        locationProductId = productId,
        userProvidedQuantityOrdered = BigDecimal("2.0000"),
        unitId = unitId,
        unitCost = BigDecimal("10.0000"),
      )
    ),
  )

  @Test
  fun `an unchanged draft is allowed even when decimals and timestamp offsets differ in representation`() {
    `when`(purchaseDraftSnapshotFetcher.getDraftState(purchaseId)).thenReturn(matchingState())

    assertDoesNotThrow { guard.guardUnchanged(linkedSession()) }
  }

  @Test
  fun `a header change outside the session is refused`() {
    val changed = matchingState().copy(notes = "Someone else changed this")
    `when`(purchaseDraftSnapshotFetcher.getDraftState(purchaseId)).thenReturn(changed)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      guard.guardUnchanged(linkedSession())
    }

    assertEquals(
      "Purchase PO-0042 was changed elsewhere. Refresh the page and reopen it from the Purchases list.",
      refusal.message,
    )
  }

  @Test
  fun `a line change outside the session is refused`() {
    val changed = matchingState().copy(
      lines = listOf(
        PurchaseDraftLineStateDto(
          id = lineId,
          locationProductId = productId,
          userProvidedQuantityOrdered = BigDecimal("3.0000"),
          unitId = unitId,
          unitCost = BigDecimal("10.0000"),
        )
      )
    )
    `when`(purchaseDraftSnapshotFetcher.getDraftState(purchaseId)).thenReturn(changed)

    assertThrows(LibertyGenericException::class.java) {
      guard.guardUnchanged(linkedSession())
    }
  }

  @Test
  fun `a status change outside the session is refused`() {
    val changed = matchingState().copy(purchaseStatus = PurchaseStatus.ORDERED)
    `when`(purchaseDraftSnapshotFetcher.getDraftState(purchaseId)).thenReturn(changed)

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
