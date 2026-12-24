package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyMap
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class PurchaseSessionLineChangeApplierTest {

  private val contextBuilder = mock(PurchaseSessionLineChangeContextBuilder::class.java)
  private val applier = PurchaseSessionLineChangeApplier(contextBuilder)

  private val milkProductId = UUID.randomUUID()
  private val milkBaseUnitId = UUID.randomUUID()
  private val crateUnitId = UUID.randomUUID()
  private val breadProductId = UUID.randomUUID()
  private val breadBaseUnitId = UUID.randomUUID()
  private val breadSummary = LocationProductSummaryDto(
    id = breadProductId,
    referenceNumber = "P-2",
    orgProductId = UUID.randomUUID(),
    productName = "Bread",
    productGroupName = "Bakery",
    baseUnitId = breadBaseUnitId,
  )
  private val milkLine = purchaseSessionLine(
    identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()),
    referenceNumber = "POL-1",
    locationProductId = milkProductId,
    baseUnitId = milkBaseUnitId,
    quantityOrdered = "2",
    unitId = crateUnitId,
    storageUnitsPerUserProvidedUnit = 12,
    unitCost = "10.00",
  )
  private val session = purchaseSession(lines = listOf(milkLine))

  @Test
  fun `an addition is appended with the product label, base unit, and defaults`() {
    `when`(contextBuilder.buildContext(anyList(), anyList(), anyMap())).thenReturn(
      context(
        productSummaries = mapOf(breadProductId to breadSummary),
        storageUnitsByProduct = mapOf(breadProductId to 6L),
      )
    )

    val updated = applier.applyAdditionsAndUpdates(
      session = session,
      purchaseSessionLineRequestDto = PurchaseSessionLineRequestDto(
        additions = listOf(
          PurchaseSessionLineAddDto(
            locationProductId = breadProductId,
            userProvidedQuantityOrdered = quantityOf("3"),
          )
        )
      ),
      linesByKey = session.lines.associateBy { it.identity.key() },
    )

    assertEquals(2, updated.lines.size)
    val breadLine = updated.lines.last()
    assertTrue(!breadLine.identity.isPersisted())
    assertEquals(breadProductId, breadLine.locationProductId)
    assertEquals(breadSummary.label, breadLine.productLabel)
    assertEquals(breadSummary.printLabel, breadLine.productPrintLabel)
    assertEquals(breadBaseUnitId, breadLine.baseUnitId)
    assertEquals(breadBaseUnitId, breadLine.unitId)
    assertEquals(6L, breadLine.storageUnitsPerUserProvidedUnit)
    assertEquals(BigDecimal("3"), breadLine.userProvidedQuantityOrdered)
    assertEquals(BigDecimal("0.00"), breadLine.unitCost)
  }

  @Test
  fun `an update changes quantity, unit, conversion, and cost on the existing line`() {
    `when`(contextBuilder.buildContext(anyList(), anyList(), anyMap())).thenReturn(
      context(newStorageUnitsByLineKey = mapOf(milkLine.identity.key() to 1L))
    )

    val updated = applier.applyAdditionsAndUpdates(
      session = session,
      purchaseSessionLineRequestDto = PurchaseSessionLineRequestDto(
        updates = listOf(
          PurchaseSessionLineUpdateDto(
            identity = milkLine.identity,
            userProvidedQuantityOrdered = quantityOf("5"),
            unitId = milkBaseUnitId,
            unitCost = Money.of(BigDecimal("11.50")),
          )
        )
      ),
      linesByKey = session.lines.associateBy { it.identity.key() },
    )

    val milkAfterUpdate = updated.lines.single()
    assertEquals(milkLine.identity, milkAfterUpdate.identity)
    assertEquals(BigDecimal("5"), milkAfterUpdate.userProvidedQuantityOrdered)
    assertEquals(milkBaseUnitId, milkAfterUpdate.unitId)
    assertEquals(1L, milkAfterUpdate.storageUnitsPerUserProvidedUnit)
    assertEquals(BigDecimal("11.50"), milkAfterUpdate.unitCost)
    assertEquals("POL-1", milkAfterUpdate.referenceNumber)
  }

  @Test
  fun `an update without a unit change keeps the stored conversion factor`() {
    `when`(contextBuilder.buildContext(anyList(), anyList(), anyMap())).thenReturn(context())

    val updated = applier.applyAdditionsAndUpdates(
      session = session,
      purchaseSessionLineRequestDto = PurchaseSessionLineRequestDto(
        updates = listOf(
          PurchaseSessionLineUpdateDto(
            identity = milkLine.identity,
            userProvidedQuantityOrdered = quantityOf("5"),
            unitId = crateUnitId,
            unitCost = Money.of(BigDecimal("10.00")),
          )
        )
      ),
      linesByKey = session.lines.associateBy { it.identity.key() },
    )

    assertEquals(12L, updated.lines.single().storageUnitsPerUserProvidedUnit)
  }

  @Test
  fun `removing a saved line records its id for deletion on save`() {
    val removed = applier.removeLines(session, listOf(milkLine.identity))

    assertTrue(removed.lines.isEmpty())
    assertEquals(setOf(milkLine.identity.id), removed.removedLineIds)
  }

  @Test
  fun `removing a transient line records nothing for deletion`() {
    val transientLine = purchaseSessionLine(identity = PurchaseSessionLineIdentity.mintFreshIdentity())
    val sessionWithTransientLine = purchaseSession(lines = listOf(transientLine))

    val removed = applier.removeLines(sessionWithTransientLine, listOf(transientLine.identity))

    assertTrue(removed.lines.isEmpty())
    assertTrue(removed.removedLineIds.isEmpty())
  }

  @Test
  fun `removing a line that is not in the session is refused`() {
    val refusal = assertThrows(LibertyGenericException::class.java) {
      applier.removeLines(session, listOf(PurchaseSessionLineIdentity.mintFreshIdentity()))
    }

    assertEquals(
      "A product you removed is no longer in this purchase. Refresh the page and try again.",
      refusal.message,
    )
  }

  private fun context(
    productSummaries: Map<UUID, LocationProductSummaryDto> = emptyMap(),
    storageUnitsByProduct: Map<UUID, Long> = emptyMap(),
    newStorageUnitsByLineKey: Map<UUID, Long> = emptyMap(),
  ) = PurchaseSessionLineChangeContext(
    productSummariesById = productSummaries,
    storageUnitsPerUserProvidedUnitByLocationProductId = storageUnitsByProduct,
    newStorageUnitsPerUserProvidedUnitByLineKey = newStorageUnitsByLineKey,
  )

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
