package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import app.myliberty.easy_records.locations.business.core.lock.api.EntityAdvisoryLock
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockDeclarationFetcher
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockResponseDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockService
import app.myliberty.easy_records.locations.business.retail.stock_revision.ConsumerCostRestatementPropagator
import app.myliberty.easy_records.locations.business.retail.stock_revision.LayerRevisionAssessment
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessment
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessor
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.stock_revision.ReplayResult
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockLayerReviser
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockLayerRevisionRequest
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionEntity
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionOutcome
import app.myliberty.easy_records.locations.business.retail.stock_revision.StockRevisionSourceType
import app.myliberty.easy_records.locations.business.retail.stock_revision.ValidatedOpeningStockRevision
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.BlockedChangeException
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class OpeningStockRevisionInitiatorTest {

    private val openingStockDeclarationFetcher = mock(OpeningStockDeclarationFetcher::class.java)
    private val openingStockService = mock(OpeningStockService::class.java)
    private val entityAdvisoryLock = mock(EntityAdvisoryLock::class.java)
    private val openingStockRevisionAssessor = mock(OpeningStockRevisionAssessor::class.java)
    private val stockLayerReviser = mock(StockLayerReviser::class.java)
    private val openingStockRevisionHandlerForKafka = mock(OpeningStockRevisionHandlerForKafka::class.java)
    private val consumerCostRestatementPropagator = mock(ConsumerCostRestatementPropagator::class.java)
    private val openingStockRevisionInitiator = OpeningStockRevisionInitiator(
        openingStockDeclarationFetcher,
        openingStockService,
        entityAdvisoryLock,
        openingStockRevisionAssessor,
        stockLayerReviser,
        openingStockRevisionHandlerForKafka,
        consumerCostRestatementPropagator,
    )

    private val openingStockId = UUID.randomUUID()
    private val locationProductId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val stockEntryBeingRevisedId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(unitId, "pcs", 1L, unitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))), unitId
    )
    private val openingStockRevisionRequest = OpeningStockRevisionRequest(
        openingStockId = openingStockId,
        userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal("8")),
        quantityUnitId = unitId,
        unitCost = PositiveMoney.of(BigDecimal("10.00")),
        reason = "Recounted",
    )
    private val validatedOpeningStockRevision = ValidatedOpeningStockRevision(
        openingStockId = openingStockId,
        openingStockReferenceNumber = "OPST000001",
        locationProductId = locationProductId,
        stockEntryBeingRevisedId = stockEntryBeingRevisedId,
        previousUserProvidedQuantity = BigDecimal("10"),
        previousUnitId = unitId,
        previousUnitCost = BigDecimal("10.00"),
        previousTotalCost = BigDecimal("100.00"),
        previousStorageQuantity = ExactQuantity.ofStorage(BigDecimal("10")),
        replacementUserProvidedQuantity = BigDecimal("8"),
        replacementUnitId = unitId,
        replacementUnitCost = BigDecimal("10.00"),
        replacementStorageUnitsPerUserProvidedUnit = 1L,
        replacementTotalCost = BigDecimal("80.00"),
    )
    private val stockRevision = StockRevisionEntity(
        sourceType = StockRevisionSourceType.OPENING_STOCK,
        sourceReferenceNumber = "OPST000001",
        revisedStockEntryId = stockEntryBeingRevisedId,
        replacementStockEntryId = UUID.randomUUID(),
        reason = "Recounted",
    )
    private val stockRevisionOutcome = StockRevisionOutcome(stockRevision, emptyList())
    private val openingStockResponseDto = mock(OpeningStockResponseDto::class.java)

    private fun assessmentWith(problems: List<BlockingProblem>) = OpeningStockRevisionAssessment(
        validatedOpeningStockRevision,
        LayerRevisionAssessment(
            quantityBreakdown, ReplayResult(emptyList(), problems), null, null,
            validatedOpeningStockRevision.replacementStorageQuantity
        )
    )

    private fun givenDeclaration() {
        `when`(openingStockDeclarationFetcher.getById(openingStockId))
            .thenReturn(OpeningStockDeclarationDto(openingStockId, "OPST000001", locationProductId))
    }

    @Test
    fun `the product is locked first, then the layer revised, the head event published and the consumers restated`() {
        givenDeclaration()
        `when`(openingStockRevisionAssessor.assess(openingStockRevisionRequest)).thenReturn(assessmentWith(emptyList()))
        `when`(stockLayerReviser.revise(any(StockLayerRevisionRequest::class.java) ?: unusedLayerRevisionRequest()))
            .thenReturn(stockRevisionOutcome)
        `when`(openingStockService.getById(openingStockId)).thenReturn(openingStockResponseDto)

        val response = openingStockRevisionInitiator.initiateOpeningStockRevision(openingStockRevisionRequest)

        assertEquals(openingStockResponseDto, response)
        val ordered = inOrder(
            entityAdvisoryLock, openingStockRevisionAssessor, stockLayerReviser,
            openingStockRevisionHandlerForKafka, consumerCostRestatementPropagator
        )
        ordered.verify(entityAdvisoryLock).acquire(LockNamespaces.PRODUCT, locationProductId)
        ordered.verify(openingStockRevisionAssessor).assess(openingStockRevisionRequest)
        ordered.verify(stockLayerReviser).revise(any(StockLayerRevisionRequest::class.java) ?: unusedLayerRevisionRequest())
        ordered.verify(openingStockRevisionHandlerForKafka)
            .publish(stockRevision, BigDecimal("100.00"), BigDecimal("80.00"))
        ordered.verify(consumerCostRestatementPropagator).propagate(stockRevisionOutcome)
    }

    @Test
    fun `the layer is revised as an opening stock revision of the current layer`() {
        givenDeclaration()
        `when`(openingStockRevisionAssessor.assess(openingStockRevisionRequest)).thenReturn(assessmentWith(emptyList()))
        `when`(stockLayerReviser.revise(any(StockLayerRevisionRequest::class.java) ?: unusedLayerRevisionRequest()))
            .thenReturn(stockRevisionOutcome)

        openingStockRevisionInitiator.initiateOpeningStockRevision(openingStockRevisionRequest)

        val requestCaptor = ArgumentCaptor.forClass(StockLayerRevisionRequest::class.java)
        verify(stockLayerReviser).revise(requestCaptor.capture() ?: unusedLayerRevisionRequest())
        val layerRevisionRequest = requestCaptor.value
        assertEquals(StockRevisionSourceType.OPENING_STOCK, layerRevisionRequest.sourceType)
        assertEquals("OPST000001", layerRevisionRequest.sourceReferenceNumber)
        assertEquals(stockEntryBeingRevisedId, layerRevisionRequest.stockEntryBeingRevisedId)
        assertEquals("Recounted", layerRevisionRequest.reason)
        val replacementLayerRequest = layerRevisionRequest.stockReplacementLayerRequestFactory.create("STRV000009")
        assertEquals("OPST000001", replacementLayerRequest.documentReference)
        assertEquals("STRV000009", replacementLayerRequest.detailReference)
        assertEquals(BigDecimal("80.00"), replacementLayerRequest.batchCost)
    }

    @Test
    fun `a blocked assessment stops the change before anything is written`() {
        givenDeclaration()
        val problem = BlockingProblem("SALE1", "Cannot be covered", "Blocks the save")
        `when`(openingStockRevisionAssessor.assess(openingStockRevisionRequest)).thenReturn(assessmentWith(listOf(problem)))

        assertThrows(BlockedChangeException::class.java) {
            openingStockRevisionInitiator.initiateOpeningStockRevision(openingStockRevisionRequest)
        }

        verifyNoInteractions(
            stockLayerReviser, openingStockRevisionHandlerForKafka, consumerCostRestatementPropagator
        )
    }

    @Test
    fun `a blank reason is refused before the product is locked`() {
        assertThrows(LibertyGenericException::class.java) {
            openingStockRevisionInitiator.initiateOpeningStockRevision(openingStockRevisionRequest.copy(reason = " "))
        }

        verifyNoInteractions(entityAdvisoryLock, openingStockRevisionAssessor)
    }

    private fun unusedLayerRevisionRequest() = StockLayerRevisionRequest(
        sourceType = StockRevisionSourceType.OPENING_STOCK,
        sourceReferenceNumber = "",
        locationProductId = locationProductId,
        stockEntryBeingRevisedId = stockEntryBeingRevisedId,
        reason = "",
        stockReplacementLayerRequestFactory = { throw IllegalStateException("unused") },
    )
}
