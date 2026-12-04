package app.myliberty.easy_records.locations.business.retail.stock.api.read

import app.myliberty.easy_records.locations.business.retail.stock.StockEntryEntity
import app.myliberty.easy_records.locations.business.retail.stock.StockEntryRepository
import app.myliberty.easy_records.locations.business.retail.stock.StockMovementEntity
import app.myliberty.easy_records.locations.business.retail.stock.StockMovementRepository
import app.myliberty.easy_records.locations.business.retail.stock.api.StockEntryStatus
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class CurrentOpeningStockLayerFetcherTest {

    private val stockEntryRepository = mock(StockEntryRepository::class.java)
    private val stockMovementRepository = mock(StockMovementRepository::class.java)
    private val currentOpeningStockLayerFetcher =
        CurrentOpeningStockLayerFetcher(stockEntryRepository, stockMovementRepository)

    private val unitId = UUID.randomUUID()

    private fun currentLayer(documentReference: String, storageBatchSize: String, batchCost: String) =
        StockEntryEntity(
            locationProductId = UUID.randomUUID(),
            sourceType = StockItemSource.OPENING_STOCK,
            documentReference = documentReference,
            storageBatchSize = BigDecimal(storageBatchSize),
            storageQuantityRemaining = BigDecimal(storageBatchSize),
            priority = 0,
            unitCost = BigDecimal.ONE,
            batchCost = BigDecimal(batchCost),
            costRemaining = BigDecimal(batchCost),
        ).also {
            it.id = UUID.randomUUID()
            it.referenceNumber = "STE-$documentReference"
        }

    private fun inboundMovement(stockEntry: StockEntryEntity, storageUnitsPerUserProvidedUnit: Long) =
        StockMovementEntity(
            stockEntryId = stockEntry.id!!,
            locationProductId = stockEntry.locationProductId,
            movementType = MovementType.OPENING_STOCK,
            storageMovedQuantity = stockEntry.storageBatchSize,
            wholeLineQuantityText = "${stockEntry.storageBatchSize} Pieces",
            storageRemainingQuantity = stockEntry.storageBatchSize,
            movedCost = stockEntry.batchCost,
            storageMovedBreakdownText = "${stockEntry.storageBatchSize} Pieces",
            storageRemainingBreakdownText = "${stockEntry.storageBatchSize} Pieces",
            documentReference = stockEntry.documentReference,
            unitId = unitId,
            storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
        )

    private fun givenCurrentLayers(documentReferences: List<String>, stockEntries: List<StockEntryEntity>) {
        `when`(
            stockEntryRepository.findCurrentByDocumentReferences(
                documentReferences, StockItemSource.OPENING_STOCK, StockEntryStatus.REPLACED
            )
        ).thenReturn(stockEntries)
    }

    private fun givenInboundMovements(stockEntries: List<StockEntryEntity>, movements: List<StockMovementEntity>) {
        `when`(
            stockMovementRepository.findByStockEntryIdInAndMovementType(
                stockEntries.map { it.id!! }, MovementType.OPENING_STOCK
            )
        ).thenReturn(movements)
    }

    @Test
    fun `no document references are looked up without touching the database`() {
        val currentLayers = currentOpeningStockLayerFetcher.findByDocumentReferences(emptyList())

        assertTrue(currentLayers.isEmpty())
        verifyNoInteractions(stockEntryRepository, stockMovementRepository)
    }

    @Test
    fun `a current layer carries its batch figures and the unit its quantity was entered in`() {
        val stockEntry = currentLayer("OPST000001", "24", "120.00")
        givenCurrentLayers(listOf("OPST000001"), listOf(stockEntry))
        givenInboundMovements(listOf(stockEntry), listOf(inboundMovement(stockEntry, 12L)))

        val currentLayer = currentOpeningStockLayerFetcher.findByDocumentReferences(listOf("OPST000001"))
            .getValue("OPST000001")

        assertEquals(stockEntry.id, currentLayer.stockEntryId)
        assertEquals(0, BigDecimal("24").compareTo(currentLayer.storageBatchSize))
        assertEquals(0, BigDecimal("120.00").compareTo(currentLayer.batchCost))
        assertEquals(unitId, currentLayer.unitId)
        assertEquals(12L, currentLayer.storageUnitsPerUserProvidedUnit)
    }

    @Test
    fun `a current layer without its inbound movement is reported by its reference`() {
        val stockEntry = currentLayer("OPST000001", "24", "120.00")
        givenCurrentLayers(listOf("OPST000001"), listOf(stockEntry))
        givenInboundMovements(listOf(stockEntry), emptyList())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            currentOpeningStockLayerFetcher.findByDocumentReferences(listOf("OPST000001"))
        }

        assertEquals("Opening stock layer STE-OPST000001 has no inbound movement.", refusal.message)
    }

    @Test
    fun `requiring a reference with no current layer names every missing reference in order`() {
        val stockEntry = currentLayer("OPST000001", "24", "120.00")
        val documentReferences = listOf("OPST000003", "OPST000001", "OPST000002")
        givenCurrentLayers(documentReferences, listOf(stockEntry))
        givenInboundMovements(listOf(stockEntry), listOf(inboundMovement(stockEntry, 1L)))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            currentOpeningStockLayerFetcher.requireByDocumentReferences(documentReferences)
        }

        assertEquals("Opening stock OPST000002, OPST000003 has no current stock layer.", refusal.message)
    }

    @Test
    fun `requiring references that all have a current layer returns them keyed by reference`() {
        val firstEntry = currentLayer("OPST000001", "24", "120.00")
        val secondEntry = currentLayer("OPST000002", "5", "50.00")
        val documentReferences = listOf("OPST000001", "OPST000002")
        givenCurrentLayers(documentReferences, listOf(firstEntry, secondEntry))
        givenInboundMovements(
            listOf(firstEntry, secondEntry), listOf(inboundMovement(firstEntry, 1L), inboundMovement(secondEntry, 1L))
        )

        val currentLayers = currentOpeningStockLayerFetcher.requireByDocumentReferences(documentReferences)

        assertEquals(setOf("OPST000001", "OPST000002"), currentLayers.keys)
        assertEquals(secondEntry.id, currentLayers.getValue("OPST000002").stockEntryId)
    }
}
