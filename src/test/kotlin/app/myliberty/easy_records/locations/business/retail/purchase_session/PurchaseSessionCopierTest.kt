package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionCopierTest {

  private val fetcher = mock(PurchaseDraftSnapshotFetcher::class.java)
  private val copier = PurchaseSessionCopier(fetcher)

  @Test
  fun `copying a purchase creates an unsaved session with fresh transient lines and preserved costs`() {
    val sourcePurchaseId = UUID.randomUUID()
    val sourceLineId = UUID.randomUUID()
    val productId = UUID.randomUUID()
    val unitId = UUID.randomUUID()
    `when`(fetcher.getDraftSnapshot(sourcePurchaseId)).thenReturn(
      purchaseDraftSnapshot(
        purchaseId = sourcePurchaseId,
        status = PurchaseStatus.ORDERED,
        lines = listOf(
          purchaseDraftLineSnapshot(
            id = sourceLineId,
            locationProductId = productId,
            quantityOrdered = "3",
            unitId = unitId,
            unitCost = "7.50",
          )
        ),
      )
    )

    val copy = copier.copyFromPurchase(UUID.randomUUID(), sourcePurchaseId)

    assertNull(copy.purchaseId)
    assertNull(copy.referenceNumber)
    assertEquals(testSupplierId, copy.header.supplierId)
    assertEquals("Call before delivery", copy.header.notes)
    assertNull(copy.header.dateOrdered)
    assertNull(copy.header.orderedById)
    val copiedLine = copy.lines.single()
    assertTrue(!copiedLine.identity.isPersisted())
    assertNotEquals(sourceLineId, copiedLine.identity.id)
    assertNull(copiedLine.referenceNumber)
    assertEquals(productId, copiedLine.locationProductId)
    assertEquals(unitId, copiedLine.unitId)
    assertEquals(0, copiedLine.userProvidedQuantityOrdered.compareTo(java.math.BigDecimal("3")))
    assertEquals(0, copiedLine.unitCost.compareTo(java.math.BigDecimal("7.50")))
  }
}
