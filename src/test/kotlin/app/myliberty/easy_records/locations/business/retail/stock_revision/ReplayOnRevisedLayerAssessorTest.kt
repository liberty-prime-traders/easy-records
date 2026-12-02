package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.StockEntryFifoDto
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ReplacementLayerPreview
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerPreviewer
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRequest
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class ReplayOnRevisedLayerAssessorTest {

    private val netConsumptionCalculator = mock(NetConsumptionCalculator::class.java)
    private val stockReplacementLayerPreviewer = mock(StockReplacementLayerPreviewer::class.java)
    private val replayPlanner = mock(ReplayPlanner::class.java)
    private val reservationShortfallChecker = mock(ReservationShortfallChecker::class.java)
    private val replayOnRevisedLayerAssessor = ReplayOnRevisedLayerAssessor(
        netConsumptionCalculator, stockReplacementLayerPreviewer, replayPlanner, reservationShortfallChecker
    )

    private val locationProductId = UUID.randomUUID()
    private val stockEntryBeingRevisedId = UUID.randomUUID()
    private val replacementStockEntryId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(unitId, "pcs", 1L, unitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))), unitId
    )
    private val replacementStorageQuantity = ExactQuantity.ofStorage(BigDecimal("8"))
    private val storageQuantityChange = ExactQuantity.ofStorage(BigDecimal("-2"))
    private val previewReplacementLayerRequest = StockReplacementLayerRequest(
        locationProductId,
        StockItemSource.PURCHASE,
        MovementType.PURCHASE_RECEIVED,
        "DOC1",
        "PREVIEW",
        "PREVIEW",
        BigDecimal("8"),
        unitId,
        1L,
        BigDecimal("40.00"),
        stockEntryBeingRevisedId
    )
    private val referencesHandedToFactory = mutableListOf<String>()
    private val layerRevisionAssessmentRequest = LayerRevisionAssessmentRequest(
        stockEntryBeingRevisedId = stockEntryBeingRevisedId,
        locationProductId = locationProductId,
        quantityBreakdown = quantityBreakdown,
        replacementStorageQuantity = replacementStorageQuantity,
        storageQuantityChange = storageQuantityChange,
        previewReplacementLayerRequestFactory = { stockRevisionReferenceNumber ->
            referencesHandedToFactory.add(stockRevisionReferenceNumber)
            previewReplacementLayerRequest
        },
    )
    private val fifoEntries = emptyList<StockEntryFifoDto>()

    private fun consumption(movementType: MovementType) = StockEntryConsumptionTestData.consumption(
        movementType,
        stockEntryId = stockEntryBeingRevisedId,
        locationProductId = locationProductId,
        unitId = unitId,
        documentReference = "DOC9",
        detailReference = "DOCL9",
    )

    private fun givenReplay(consumptions: List<StockEntryConsumption>, replayResult: ReplayResult) {
        `when`(netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId)).thenReturn(consumptions)
        `when`(stockReplacementLayerPreviewer.previewReplacement(previewReplacementLayerRequest))
            .thenReturn(ReplacementLayerPreview(fifoEntries, replacementStockEntryId))
        `when`(replayPlanner.planReplayForPreview(consumptions, fifoEntries, "PREVIEW", quantityBreakdown))
            .thenReturn(replayResult)
    }

    private fun shortfall() = ReservationShortfall(
        listOf(BlockingProblem("SAL1 (draft)", "Draft sale.", "Remove it.")),
        "Sugar",
        ExactQuantity.ZERO,
        ExactQuantity.ofStorage(BigDecimal("3"))
    )

    @Test
    fun `a consumer that cannot be restated is reported and nothing is replayed or checked`() {
        `when`(netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId))
            .thenReturn(listOf(consumption(MovementType.TRANSFER_OUT)))

        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(layerRevisionAssessmentRequest)

        assertEquals(listOf("DOC9"), layerRevisionAssessment.replayResult.problems.map { it.documentReference })
        assertNull(layerRevisionAssessment.replacementStockEntryId)
        assertNull(layerRevisionAssessment.reservationShortfall)
        verifyNoInteractions(stockReplacementLayerPreviewer, replayPlanner, reservationShortfallChecker)
    }

    @Test
    fun `the preview layer is built with the placeholder reference of the stock revision not yet drawn`() {
        givenReplay(emptyList(), ReplayResult(emptyList(), emptyList()))

        replayOnRevisedLayerAssessor.assess(layerRevisionAssessmentRequest)

        assertEquals(listOf(PREVIEW_REFERENCE), referencesHandedToFactory)
    }

    @Test
    fun `a replay that cannot be covered blocks the save and the reservation check is skipped`() {
        val uncovered = BlockingProblem("SAL2", "Sale.", "Enter more.")
        givenReplay(listOf(consumption(MovementType.SALE)), ReplayResult(emptyList(), listOf(uncovered)))

        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(layerRevisionAssessmentRequest)

        assertEquals(listOf(uncovered), layerRevisionAssessment.blockingProblems)
        assertEquals(replacementStockEntryId, layerRevisionAssessment.replacementStockEntryId)
        verifyNoInteractions(reservationShortfallChecker)
    }

    @Test
    fun `a clean replay still reports the reservation shortfall the change would cause`() {
        val consumptions = listOf(consumption(MovementType.SALE))
        givenReplay(consumptions, ReplayResult(emptyList(), emptyList()))
        val reservationShortfall = shortfall()
        `when`(
            reservationShortfallChecker.shortfallAfterPendingChange(
                locationProductId, storageQuantityChange, quantityBreakdown
            )
        ).thenReturn(reservationShortfall)

        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(layerRevisionAssessmentRequest)

        assertEquals(reservationShortfall, layerRevisionAssessment.reservationShortfall)
        assertEquals(reservationShortfall.blockingProblems, layerRevisionAssessment.blockingProblems)
        assertEquals(replacementStorageQuantity, layerRevisionAssessment.replacementStorageQuantity)
    }

    @Test
    fun `a clean replay with no shortfall has no blocking problems`() {
        givenReplay(emptyList(), ReplayResult(emptyList(), emptyList()))

        val layerRevisionAssessment = replayOnRevisedLayerAssessor.assess(layerRevisionAssessmentRequest)

        assertTrue(layerRevisionAssessment.blockingProblems.isEmpty())
    }
}
