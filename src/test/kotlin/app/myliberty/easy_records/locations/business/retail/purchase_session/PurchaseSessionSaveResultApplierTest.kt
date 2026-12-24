package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime
import java.util.UUID

class PurchaseSessionSaveResultApplierTest {

  private val purchaseId = UUID.randomUUID()
  private val transientLine = purchaseSessionLine(identity = PurchaseSessionLineIdentity.mintFreshIdentity())

  @Test
  fun `a saved draft response turns transient lines into saved lines and links the purchase`() {
    val session = purchaseSession(
      lines = listOf(transientLine),
      removedLineIds = setOf(UUID.randomUUID()),
    )
    val savedLineId = UUID.randomUUID()
    val responseLine = purchaseLineResponse(
      id = savedLineId,
      quantityOrdered = "4",
      storageUnitsPerUserProvidedUnit = 12,
      unitCost = "9.75",
      lineTotal = "39.00",
    )
    val response = purchaseResponse(
      id = purchaseId,
      referenceNumber = "PO-0007",
      status = PurchaseStatus.DRAFT,
      notes = "Saved notes",
      dateOrdered = OffsetDateTime.parse("2026-12-12T10:00:00Z"),
      orderedById = UUID.randomUUID(),
      orderedBy = "Ordered By",
      lines = listOf(responseLine),
    )

    val applied = PurchaseSessionSaveResultApplier.apply(session, response)

    assertEquals(purchaseId, applied.purchaseId)
    assertEquals("PO-0007", applied.referenceNumber)
    assertEquals(PurchaseStatus.DRAFT, applied.originalPurchaseStatus)
    assertEquals("Saved notes", applied.header.notes)
    assertEquals("Ordered By", applied.header.orderedByName)
    assertTrue(applied.removedLineIds.isEmpty())
    val savedLine = applied.lines.single()
    assertEquals(PurchaseSessionLineIdentity.persisted(savedLineId), savedLine.identity)
    assertEquals(responseLine.locationProduct.id, savedLine.locationProductId)
    assertEquals(responseLine.locationProduct.label, savedLine.productLabel)
    assertEquals(responseLine.locationProduct.printLabel, savedLine.productPrintLabel)
    assertEquals(responseLine.locationProduct.baseUnitId, savedLine.baseUnitId)
    assertEquals(responseLine.userProvidedQuantityOrdered, savedLine.userProvidedQuantityOrdered)
    assertEquals(responseLine.unitId, savedLine.unitId)
    assertEquals(12L, savedLine.storageUnitsPerUserProvidedUnit)
    assertEquals(responseLine.unitCost, savedLine.unitCost)
    assertNotNull(applied.purchaseSignature)
    assertEquals(PurchaseDraftSignature.of(applied), applied.purchaseSignature)
  }

  @Test
  fun `an ordered response records the order status and its final reference`() {
    val session = purchaseSession(purchaseId = purchaseId, lines = listOf(transientLine))
    val response = purchaseResponse(
      id = purchaseId,
      referenceNumber = "PO-0008",
      status = PurchaseStatus.ORDERED,
      lines = listOf(purchaseLineResponse()),
    )

    val applied = PurchaseSessionSaveResultApplier.apply(session, response)

    assertEquals(PurchaseStatus.ORDERED, applied.originalPurchaseStatus)
    assertEquals("PO-0008", applied.referenceNumber)
    assertEquals(purchaseId, applied.purchaseId)
    assertNull(applied.purchaseSignature)
  }

  @Test
  fun `the response header replaces the session header`() {
    val session = purchaseSession(lines = listOf(transientLine))
    val response = purchaseResponse(
      supplierId = UUID.randomUUID(),
      supplierName = "New Supplier",
      notes = null,
      dateOrdered = null,
      orderedById = null,
      orderedBy = null,
      lines = listOf(purchaseLineResponse()),
    )

    val applied = PurchaseSessionSaveResultApplier.apply(session, response)

    assertEquals(response.supplierId, applied.header.supplierId)
    assertEquals("New Supplier", applied.header.supplierName)
    assertNull(applied.header.notes)
    assertNull(applied.header.dateOrdered)
    assertNull(applied.header.orderedById)
    assertNull(applied.header.orderedByName)
  }
}
