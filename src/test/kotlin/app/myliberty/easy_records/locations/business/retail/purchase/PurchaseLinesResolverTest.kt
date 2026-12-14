package app.myliberty.easy_records.locations.business.retail.purchase

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseUpdateDto
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import java.math.BigDecimal
import java.util.UUID

class PurchaseLinesResolverTest {

    private val purchaseId = UUID.randomUUID()
    private val milkLineId = UUID.randomUUID()
    private val breadLineId = UUID.randomUUID()
    private val milkLine = purchaseLineWithId(milkLineId)
    private val breadLine = purchaseLineWithId(breadLineId)

    private val purchaseLineRepository = mock(PurchaseLineRepository::class.java).also {
        `when`(it.findByPurchaseIdIn(listOf(purchaseId))).thenReturn(listOf(milkLine, breadLine))
    }
    private val purchaseLinesResolver = PurchaseLinesResolver(
        purchaseLineRepository,
        mock(LocationProductService::class.java),
        mock(LocationProductDataFetcher::class.java)
    )

    @Test
    fun `a removed line is deleted and the other line stays`() {
        val lineUpdateResult = purchaseLinesResolver.detanglePurchaseLines(
            purchaseId,
            PurchaseUpdateDto(id = purchaseId, linesToRemove = setOf(milkLineId))
        )

        assertEquals(listOf(milkLine), lineUpdateResult.toDelete)
        assertEquals(listOf(breadLine), lineUpdateResult.resultingLines)
    }

    @Test
    fun `a removed id that is not on the purchase is skipped`() {
        val lineUpdateResult = purchaseLinesResolver.detanglePurchaseLines(
            purchaseId,
            PurchaseUpdateDto(id = purchaseId, linesToRemove = setOf(UUID.randomUUID()))
        )

        assertEquals(emptyList<PurchaseLineEntity>(), lineUpdateResult.toDelete)
        assertEquals(listOf(milkLine, breadLine), lineUpdateResult.resultingLines)
    }

    @Test
    fun `a line both updated and removed is deleted and its update is not applied`() {
        val purchaseUpdateDto = PurchaseUpdateDto(
            id = purchaseId,
            linesToUpdate = listOf(
                PurchaseLineUpdateDto(
                    id = milkLineId,
                    userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(BigDecimal("4")),
                    unitId = UUID.randomUUID(),
                    unitCost = Money.of(BigDecimal("5.00"))
                )
            ),
            linesToRemove = setOf(milkLineId)
        )

        val lineUpdateResult = purchaseLinesResolver.detanglePurchaseLines(purchaseId, purchaseUpdateDto)

        assertEquals(listOf(milkLine), lineUpdateResult.toDelete)
        assertEquals(emptyList<PurchaseLineEntity>(), lineUpdateResult.toUpdate)
        assertEquals(listOf(breadLine), lineUpdateResult.resultingLines)
        verify(milkLine, atLeastOnce()).id
        verifyNoMoreInteractions(milkLine)
    }

    private fun purchaseLineWithId(purchaseLineId: UUID): PurchaseLineEntity =
        mock(PurchaseLineEntity::class.java).also { `when`(it.id).thenReturn(purchaseLineId) }
}
