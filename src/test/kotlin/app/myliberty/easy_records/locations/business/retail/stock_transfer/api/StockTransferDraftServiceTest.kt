package app.myliberty.easy_records.locations.business.retail.stock_transfer.api

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductUnitRequestDto
import app.myliberty.easy_records.locations.business.retail.stock_transfer.ReconciledTransferLineFetcher
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftDispatchFetcher
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferResponseAssembler
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferPerspective
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDataFetcher
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferSummaryDto
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class StockTransferDraftServiceTest {

    private val orderReferenceNumber = "ORD-1"
    private val dispatchId = UUID.randomUUID()
    private val pasteProductId = UUID.randomUUID()
    private val milkProductId = UUID.randomUUID()
    private val cartonUnitId = UUID.randomUUID()
    private val bottleUnitId = UUID.randomUUID()
    private val pasteBaseUnitId = UUID.randomUUID()
    private val milkBaseUnitId = UUID.randomUUID()

    private val stockTransferOrderDataFetcher = mock(StockTransferOrderDataFetcher::class.java)
    private val stockTransferDraftDispatchFetcher = mock(StockTransferDraftDispatchFetcher::class.java)
    private val stockTransferDraftLineRepository = mock(StockTransferDraftLineRepository::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val reconciledTransferLineFetcher = mock(ReconciledTransferLineFetcher::class.java)
    private val stockTransferResponseAssembler = mock(StockTransferResponseAssembler::class.java)

    private val stockTransferDraftService = StockTransferDraftService(
        stockTransferOrderDataFetcher = stockTransferOrderDataFetcher,
        stockTransferDraftDispatchFetcher = stockTransferDraftDispatchFetcher,
        stockTransferDraftLineRepository = stockTransferDraftLineRepository,
        locationProductDataFetcher = locationProductDataFetcher,
        stockTransferResponseAssembler = stockTransferResponseAssembler,
        reconciledTransferLineFetcher = reconciledTransferLineFetcher
    )

    private val savedBatches = mutableListOf<Iterable<StockTransferDraftLineEntity>>()

    private val dispatch = StockTransferDispatchEntity(orderReferenceNumber)
        .also { it.id = dispatchId; it.referenceNumber = "DISPATCH-1" }

    private val locationProductSummaries = mapOf(
        pasteProductId to summary(pasteProductId, "LP-PASTE", "Paste", pasteBaseUnitId),
        milkProductId to summary(milkProductId, "LP-MILK", "Milk", milkBaseUnitId)
    )

    private fun summary(productId: UUID, reference: String, name: String, baseUnitId: UUID) = LocationProductSummaryDto(
        id = productId,
        referenceNumber = reference,
        orgProductId = UUID.randomUUID(),
        productName = name,
        productGroupName = "Grocery",
        baseUnitId = baseUnitId
    )

    private fun draftLine(reference: String, productId: UUID, quantity: String, unitId: UUID, storageUnits: Long = 1) =
        StockTransferDraftLineEntity(
            stockTransferDispatchId = dispatchId,
            locationProductId = productId,
            userProvidedQuantity = BigDecimal(quantity),
            unitId = unitId,
            storageUnitsPerUserProvidedUnit = storageUnits
        ).also { it.referenceNumber = reference }

    private fun quantity(value: String) = PositiveUserProvidedQuantity.of(BigDecimal(value))

    private fun draftResponse() = StockTransferResponse(
        summary = StockTransferSummaryDto(
            referenceNumber = orderReferenceNumber,
            sourceLocationName = null,
            destinationLocationName = null,
            status = StockTransferStatus.DRAFT,
            lineCount = null,
            totalDispatchedCost = null,
            dispatchedAt = null,
            dispatchedBy = null,
            notes = null
        ),
        dispatch = StockTransferDispatchResponseDto(
            id = dispatchId,
            referenceNumber = "DISPATCH-1",
            status = StockTransferStatus.DRAFT,
            dispatchedById = null,
            dispatchedAt = null,
            notes = null,
            lines = emptyList()
        ),
        receipt = null,
        perspective = StockTransferPerspective.OUTGOING
    )

    private fun givenDraftWith(vararg lines: StockTransferDraftLineEntity) {
        `when`(stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber)).thenReturn(dispatch)
        `when`(stockTransferDraftLineRepository.findByStockTransferDispatchId(dispatchId)).thenReturn(lines.toList())
        `when`(locationProductDataFetcher.findSummaryByIds(anyNonNull())).thenReturn(locationProductSummaries)
        `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull())).thenReturn(emptyMap())
        doAnswer { invocation ->
            savedBatches.add(invocation.getArgument(0))
            emptyList<StockTransferDraftLineEntity>()
        }.`when`(stockTransferDraftLineRepository).saveAll(anyNonNull<Iterable<StockTransferDraftLineEntity>>())
    }

    private fun savedDraftLine(productId: UUID): StockTransferDraftLineEntity =
        savedBatches.flatten().single { it.locationProductId == productId }

    private fun refusalFor(lineChanges: StockTransferLineRequestDto): LibertyGenericException =
        assertThrows(LibertyGenericException::class.java) {
            stockTransferDraftService.applyLineChanges(orderReferenceNumber, lineChanges)
        }

    private fun verifyNothingWasWritten() {
        verify(stockTransferDraftLineRepository, never()).saveAll(anyNonNull<Iterable<StockTransferDraftLineEntity>>())
        verify(stockTransferDraftLineRepository, never())
            .deleteAll(anyNonNull<Iterable<StockTransferDraftLineEntity>>())
    }

    @Test
    fun `adding a product saves a draft line in the product's base unit with its storage units`() {
        givenDraftWith()
        `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull())).thenReturn(
            mapOf(pasteProductId to 12L)
        )

        val expectedResponse = draftResponse()
        `when`(stockTransferResponseAssembler.buildDispatchOnly(anyNonNull(), anyNonNull(), anyNonNull()))
            .thenReturn(expectedResponse)

        val result = stockTransferDraftService.applyLineChanges(
            orderReferenceNumber,
            StockTransferLineRequestDto(additions = listOf(StockTransferLineInsertDto(pasteProductId, quantity("3"))))
        )

        assertSame(expectedResponse, result)
        val savedLine = savedDraftLine(pasteProductId)
        assertEquals(0, BigDecimal("3").compareTo(savedLine.userProvidedQuantity))
        assertEquals(pasteBaseUnitId, savedLine.unitId)
        assertEquals(12L, savedLine.storageUnitsPerUserProvidedUnit)
        assertEquals(dispatchId, savedLine.stockTransferDispatchId)
    }

    @Test
    fun `a quantity edit keeps the line's unit and asks for no storage units`() {
        val paste = draftLine("STDRL1", pasteProductId, "2", cartonUnitId, storageUnits = 6)
        givenDraftWith(paste)

        stockTransferDraftService.applyLineChanges(
            orderReferenceNumber,
            StockTransferLineRequestDto(updates = listOf(StockTransferLineUpdateDto("STDRL1", quantity("5"), null)))
        )

        assertEquals(0, BigDecimal("5").compareTo(paste.userProvidedQuantity))
        assertEquals(cartonUnitId, paste.unitId)
        assertEquals(6L, paste.storageUnitsPerUserProvidedUnit)
        verify(locationProductDataFetcher).getStorageUnitsPerUserProvidedUnit(emptyList())
    }

    @Test
    fun `changing a line's unit re-reads its storage units for the new unit`() {
        val paste = draftLine("STDRL1", pasteProductId, "2", cartonUnitId, storageUnits = 6)
        givenDraftWith(paste)
        `when`(locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(anyNonNull())).thenReturn(
            mapOf(pasteProductId to 24L)
        )

        stockTransferDraftService.applyLineChanges(
            orderReferenceNumber,
            StockTransferLineRequestDto(updates = listOf(StockTransferLineUpdateDto("STDRL1", null, bottleUnitId)))
        )

        verify(locationProductDataFetcher).getStorageUnitsPerUserProvidedUnit(
            listOf(LocationProductUnitRequestDto(pasteProductId, bottleUnitId))
        )
        assertEquals(bottleUnitId, paste.unitId)
        assertEquals(24L, paste.storageUnitsPerUserProvidedUnit)
        assertEquals(0, BigDecimal("2").compareTo(paste.userProvidedQuantity))
    }

    @Test
    fun `an update naming a line that is not on the draft is refused and nothing is written`() {
        givenDraftWith(draftLine("STDRL1", pasteProductId, "2", cartonUnitId))

        val refusal = refusalFor(
            StockTransferLineRequestDto(updates = listOf(StockTransferLineUpdateDto("STDRL9", quantity("4"), null)))
        )

        assertEquals("Line(s) not found on this draft: STDRL9", refusal.message)
        verifyNothingWasWritten()
    }

    @Test
    fun `a removal naming a line that is not on the draft is refused and nothing is written`() {
        givenDraftWith(draftLine("STDRL1", pasteProductId, "2", cartonUnitId))

        val refusal = refusalFor(StockTransferLineRequestDto(removals = listOf("STDRL9")))

        assertEquals("Line(s) not found on this draft: STDRL9", refusal.message)
        verifyNothingWasWritten()
    }

    @Test
    fun `adding a product already on the draft is refused with its label and nothing is written`() {
        givenDraftWith(draftLine("STDRL1", pasteProductId, "2", cartonUnitId))

        val refusal = refusalFor(
            StockTransferLineRequestDto(additions = listOf(StockTransferLineInsertDto(pasteProductId, quantity("1"))))
        )

        assertEquals("Product LP-PASTE - Grocery - Paste already exists on this draft", refusal.message)
        verifyNothingWasWritten()
    }

    @Test
    fun `adding the same product twice in one request is refused`() {
        givenDraftWith()

        val refusal = refusalFor(
            StockTransferLineRequestDto(
                additions = listOf(
                    StockTransferLineInsertDto(milkProductId, quantity("1")),
                    StockTransferLineInsertDto(milkProductId, quantity("2"))
                )
            )
        )

        assertEquals("Product LP-MILK - Grocery - Milk already exists on this draft", refusal.message)
        verifyNothingWasWritten()
    }

    @Test
    fun `a removal deletes its line and keeps the other pending edits in the same request`() {
        val paste = draftLine("STDRL1", pasteProductId, "2", cartonUnitId)
        val milk = draftLine("STDRL2", milkProductId, "1", milkBaseUnitId)
        givenDraftWith(paste, milk)

        stockTransferDraftService.applyLineChanges(
            orderReferenceNumber,
            StockTransferLineRequestDto(
                updates = listOf(StockTransferLineUpdateDto("STDRL1", quantity("7"), null)),
                removals = listOf("STDRL2")
            )
        )

        assertEquals(0, BigDecimal("7").compareTo(paste.userProvidedQuantity))
        verify(stockTransferDraftLineRepository).saveAll(listOf(paste))
        verify(stockTransferDraftLineRepository).deleteAll(listOf(milk))
    }

    @Test
    fun `an edit to a line removed in the same request is dropped rather than saved`() {
        val paste = draftLine("STDRL1", pasteProductId, "2", cartonUnitId)
        givenDraftWith(paste)

        stockTransferDraftService.applyLineChanges(
            orderReferenceNumber,
            StockTransferLineRequestDto(
                updates = listOf(StockTransferLineUpdateDto("STDRL1", quantity("9"), bottleUnitId)),
                removals = listOf("STDRL1")
            )
        )

        assertEquals(0, BigDecimal("2").compareTo(paste.userProvidedQuantity))
        assertEquals(cartonUnitId, paste.unitId)
        assertEquals(emptyList<StockTransferDraftLineEntity>(), savedBatches.flatten())
        verify(stockTransferDraftLineRepository).deleteAll(listOf(paste))
    }
}
