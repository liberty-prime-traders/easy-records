package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import app.myliberty.easy_records.locations.business.retail.opening_stock.OpeningStockEntity
import app.myliberty.easy_records.locations.business.retail.opening_stock.OpeningStockRepository
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerDto
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class OpeningStockAmountsFetcherTest {

    private val openingStockRepository = mock(OpeningStockRepository::class.java)
    private val currentOpeningStockLayerFetcher = mock(CurrentOpeningStockLayerFetcher::class.java)
    private val quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java)
    private val openingStockAmountsFetcher = OpeningStockAmountsFetcher(
        openingStockRepository, currentOpeningStockLayerFetcher, quantityBreakdownFactory
    )

    private val locationProductId = UUID.randomUUID()
    private val baseUnitId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(baseUnitId, "pcs", 1L, baseUnitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))),
        baseUnitId
    )

    private val openingStockId = UUID.randomUUID()

    private fun declaredOpeningStock(declaredQuantity: String) = OpeningStockEntity(
        locationProductId = locationProductId,
        userProvidedQuantity = BigDecimal(declaredQuantity),
        unitId = baseUnitId,
        storageUnitsPerUserProvidedUnit = 1L,
        totalCost = BigDecimal("100.00"),
    ).also {
        it.id = openingStockId
        it.referenceNumber = "OPST000001"
    }

    @Test
    fun `no products are looked up without touching the database`() {
        val currentByProductId = openingStockAmountsFetcher.getCurrentByProductId(emptyMap())

        assertTrue(currentByProductId.isEmpty())
        verifyNoInteractions(openingStockRepository, currentOpeningStockLayerFetcher, quantityBreakdownFactory)
    }

    @Test
    fun `the figures come from the current layer, not the declared quantity it replaced`() {
        `when`(openingStockRepository.findByLocationProductIdIn(setOf(locationProductId)))
            .thenReturn(listOf(declaredOpeningStock("10")))
        `when`(currentOpeningStockLayerFetcher.requireByDocumentReferences(listOf("OPST000001"))).thenReturn(
            mapOf(
                "OPST000001" to CurrentOpeningStockLayerDto(
                    stockEntryId = UUID.randomUUID(),
                    documentReference = "OPST000001",
                    storageBatchSize = BigDecimal("8"),
                    batchCost = BigDecimal("80.00"),
                    unitId = baseUnitId,
                    storageUnitsPerUserProvidedUnit = 1L,
                )
            )
        )
        `when`(quantityBreakdownFactory.forBaseUnits(anyNonNull<Collection<UUID>>()))
            .thenReturn(mapOf(baseUnitId to quantityBreakdown))

        val currentByProductId = openingStockAmountsFetcher.getCurrentByProductId(
            mapOf(locationProductId to baseUnitId)
        )

        val expectedBreakdown = quantityBreakdown.render(ExactQuantity.ofStorage(BigDecimal("8")))
        val current = currentByProductId.getValue(locationProductId)
        assertEquals(openingStockId, current.openingStockId)
        assertEquals(expectedBreakdown, current.breakdown)
        assertEquals(0, BigDecimal("80.00").compareTo(current.totalCost))
    }

    @Test
    fun `a product with no declared opening stock has no current figures`() {
        `when`(openingStockRepository.findByLocationProductIdIn(setOf(locationProductId))).thenReturn(emptyList())
        `when`(currentOpeningStockLayerFetcher.requireByDocumentReferences(emptyList())).thenReturn(emptyMap())
        `when`(quantityBreakdownFactory.forBaseUnits(anyNonNull<Collection<UUID>>()))
            .thenReturn(mapOf(baseUnitId to quantityBreakdown))

        val currentByProductId = openingStockAmountsFetcher.getCurrentByProductId(
            mapOf(locationProductId to baseUnitId)
        )

        assertTrue(currentByProductId.isEmpty())
    }
}
