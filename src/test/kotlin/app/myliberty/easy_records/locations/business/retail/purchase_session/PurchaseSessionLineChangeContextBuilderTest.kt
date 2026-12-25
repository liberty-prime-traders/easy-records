package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductUnitRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class PurchaseSessionLineChangeContextBuilderTest {

  private val locationProductService = mock(LocationProductService::class.java)
  private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
  private val contextBuilder = PurchaseSessionLineChangeContextBuilder(
    locationProductService,
    locationProductDataFetcher,
  )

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
    locationProductId = milkProductId,
    baseUnitId = milkBaseUnitId,
    unitId = crateUnitId,
    storageUnitsPerUserProvidedUnit = 12,
  )

  @Test
  fun `additions are guarded as active and resolved in their base unit when no unit is given`() {
    `when`(locationProductDataFetcher.findSummaryByIds(listOf(breadProductId)))
      .thenReturn(mapOf(breadProductId to breadSummary))
    `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull()))
      .thenReturn(mapOf(breadProductId to 6L))

    val context = contextBuilder.buildContext(
      additions = listOf(
        PurchaseSessionLineAddDto(
          locationProductId = breadProductId,
          userProvidedQuantityOrdered = quantityOf("1"),
        )
      ),
      updates = emptyList(),
      linesByKey = emptyMap(),
    )

    verify(locationProductService).guardAllActive(listOf(breadProductId))
    verify(locationProductDataFetcher).getStorageUnitsPerUserProvidedUnit(
      listOf(LocationProductUnitRequestDto(breadProductId, breadBaseUnitId))
    )
    assertEquals(mapOf(breadProductId to breadSummary), context.productSummariesById)
    assertEquals(6L, context.storageUnitsPerUserProvidedUnitByLocationProductId[breadProductId])
  }

  @Test
  fun `adding a product that is no longer available is refused with a typed failure`() {
    `when`(locationProductDataFetcher.findSummaryByIds(listOf(breadProductId)))
      .thenReturn(emptyMap())

    val refusal = assertThrows(PurchaseFailure::class.java) {
      contextBuilder.buildContext(
        additions = listOf(
          PurchaseSessionLineAddDto(
            locationProductId = breadProductId,
            userProvidedQuantityOrdered = quantityOf("1"),
          )
        ),
        updates = emptyList(),
        linesByKey = emptyMap(),
      )
    }

    assertEquals(PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE, refusal.code)
    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
    verifyNoInteractions(locationProductService)
  }

  @Test
  fun `adding an inactive product is refused as unavailable`() {
    `when`(locationProductDataFetcher.findSummaryByIds(listOf(breadProductId)))
      .thenReturn(mapOf(breadProductId to breadSummary))
    doThrow(LibertyGenericException("Inactive products are not allowed"))
      .`when`(locationProductService).guardAllActive(listOf(breadProductId))

    val refusal = assertThrows(PurchaseFailure::class.java) {
      contextBuilder.buildContext(
        additions = listOf(
          PurchaseSessionLineAddDto(
            locationProductId = breadProductId,
            userProvidedQuantityOrdered = quantityOf("1"),
          )
        ),
        updates = emptyList(),
        linesByKey = emptyMap(),
      )
    }

    assertEquals(PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE, refusal.code)
    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
    verify(locationProductDataFetcher, never()).getStorageUnitsPerUserProvidedUnit(anyNonNull())
  }

  @Test
  fun `an update whose product is missing from the conversion lookup is refused as unavailable`() {
    `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull()))
      .thenThrow(NoSuchElementException("missing product"))

    val refusal = assertThrows(PurchaseFailure::class.java) {
      contextBuilder.buildContext(
        additions = emptyList(),
        updates = listOf(
          PurchaseSessionLineUpdateDto(
            identity = milkLine.identity,
            userProvidedQuantityOrdered = quantityOf("5"),
            unitId = milkBaseUnitId,
            unitCost = Money.of(BigDecimal("10.00")),
          )
        ),
        linesByKey = mapOf(milkLine.identity.key() to milkLine),
      )
    }

    assertEquals(PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE, refusal.code)
    assertEquals(PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE, refusal.message)
  }

  @Test
  fun `an update that changes a line's unit resolves the new conversion factor`() {
    `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull()))
      .thenReturn(mapOf(milkProductId to 1L))

    val context = contextBuilder.buildContext(
      additions = emptyList(),
      updates = listOf(
        PurchaseSessionLineUpdateDto(
          identity = milkLine.identity,
          userProvidedQuantityOrdered = quantityOf("5"),
          unitId = milkBaseUnitId,
          unitCost = Money.of(BigDecimal("10.00")),
        )
      ),
      linesByKey = mapOf(milkLine.identity.key() to milkLine),
    )

    verify(locationProductDataFetcher).getStorageUnitsPerUserProvidedUnit(
      listOf(LocationProductUnitRequestDto(milkProductId, milkBaseUnitId))
    )
    assertEquals(1L, context.newStorageUnitsPerUserProvidedUnitByLineKey[milkLine.identity.key()])
  }

  @Test
  fun `an update that keeps the line's unit does not ask for a conversion factor`() {
    val context = contextBuilder.buildContext(
      additions = emptyList(),
      updates = listOf(
        PurchaseSessionLineUpdateDto(
          identity = milkLine.identity,
          userProvidedQuantityOrdered = quantityOf("5"),
          unitId = crateUnitId,
          unitCost = Money.of(BigDecimal("10.00")),
        )
      ),
      linesByKey = mapOf(milkLine.identity.key() to milkLine),
    )

    verify(locationProductDataFetcher).getStorageUnitsPerUserProvidedUnit(emptyList())
    assertEquals(emptyMap<UUID, Long>(), context.newStorageUnitsPerUserProvidedUnitByLineKey)
  }

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
