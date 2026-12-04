package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ReplacementLayerPreview
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerPreviewer
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.OpeningStockRevisionRequest
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import app.myliberty.easy_records.util.quantity.QuantityAsEntered
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class OpeningStockRevisionAssessorTest {

    private val openingStockId = UUID.randomUUID()
    private val locationProductId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val stockEntryBeingRevisedId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(unitId, "pcs", 1L, unitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))), unitId
    )
    private val openingStockRevisionValidator = mock(OpeningStockRevisionValidator::class.java)
    private val productStockBreakdownProvider = mock(ProductStockBreakdownProvider::class.java).also {
        `when`(it.forLocationProduct(locationProductId)).thenReturn(quantityBreakdown)
    }
    private val netConsumptionCalculator = mock(NetConsumptionCalculator::class.java)
    private val stockReplacementLayerPreviewer = mock(StockReplacementLayerPreviewer::class.java)
    private val replayPlanner = mock(ReplayPlanner::class.java)
    private val reservationShortfallChecker = mock(ReservationShortfallChecker::class.java)
    private val openingStockRevisionAssessor = OpeningStockRevisionAssessor(
        openingStockRevisionValidator,
        productStockBreakdownProvider,
        ReplayOnRevisedLayerAssessor(
            netConsumptionCalculator,
            stockReplacementLayerPreviewer,
            replayPlanner,
            reservationShortfallChecker,
        ),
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

    private fun givenValidationAccepts() {
        `when`(openingStockRevisionValidator.validate(openingStockRevisionRequest))
            .thenReturn(OpeningStockRevisionValidation.Accepted(validatedOpeningStockRevision))
    }

    private fun previewReplacementLayerRequest() = OpeningStockReplacementLayerRequests.of(
        locationProductId = locationProductId,
        openingStockReferenceNumber = "OPST000001",
        stockRevisionReferenceNumber = "PREVIEW",
        userProvidedQuantity = BigDecimal("8"),
        unitId = unitId,
        storageUnitsPerUserProvidedUnit = 1L,
        totalCost = BigDecimal("80.00"),
        revisedStockEntryId = stockEntryBeingRevisedId,
    )

    private fun givenPassingRevisionWithReplay(replayResult: ReplayResult) {
        givenValidationAccepts()
        `when`(netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId))
            .thenReturn(emptyList())
        val replacementStockEntryId = UUID.randomUUID()
        `when`(stockReplacementLayerPreviewer.previewReplacement(previewReplacementLayerRequest()))
            .thenReturn(ReplacementLayerPreview(emptyList(), replacementStockEntryId))
        `when`(
            replayPlanner.planReplayForPreview(
                emptyList(), emptyList(), "PREVIEW", quantityBreakdown, RevisionSourceWording.OPENING_STOCK
            )
        ).thenReturn(replayResult)
    }

    @Test
    fun `a rejected request is reported as it is and nothing is replayed`() {
        val rejectionProblem = BlockingProblem("OPST000001", "There is nothing to revise.", "Change a figure.")
        `when`(openingStockRevisionValidator.validate(openingStockRevisionRequest))
            .thenReturn(OpeningStockRevisionValidation.Rejected(listOf(rejectionProblem)))

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)

        assertEquals(listOf(rejectionProblem), assessment.blockingProblems)
        assertNull(assessment.validatedOpeningStockRevision)
        assertNull(assessment.layerRevisionAssessment)
        verifyNoInteractions(
            productStockBreakdownProvider, netConsumptionCalculator, stockReplacementLayerPreviewer, replayPlanner,
            reservationShortfallChecker
        )
    }

    @Test
    fun `an accepted revision is replayed against the layers after its replacement`() {
        givenPassingRevisionWithReplay(ReplayResult(emptyList(), emptyList()))

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)

        assertTrue(assessment.blockingProblems.isEmpty())
        assertEquals(validatedOpeningStockRevision, assessment.validatedOpeningStockRevision)
        assertNotNull(assessment.layerRevisionAssessment?.replacementStockEntryId)
    }

    @Test
    fun `a consumer no ledger restatement covers blocks the revision and nothing is replayed`() {
        givenValidationAccepts()
        `when`(netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId)).thenReturn(
            listOf(
                StockEntryConsumption(
                    stockEntryId = stockEntryBeingRevisedId,
                    locationProductId = locationProductId,
                    consumer = StockConsumer(StockMovementOrigin("TRF1", "TRFL1"), MovementType.TRANSFER_OUT, null),
                    quantityAsEntered = QuantityAsEntered(unitId, 1L, "whole line"),
                    orderOfConsumption = OrderOfConsumption(null, null),
                    netConsumedStorageQuantity = ExactQuantity.ofStorage(BigDecimal.ONE),
                    netConsumedCost = BigDecimal("10.00"),
                )
            )
        )

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)

        assertEquals(listOf("TRF1"), assessment.blockingProblems.map { it.documentReference })
        verifyNoInteractions(replayPlanner, reservationShortfallChecker, stockReplacementLayerPreviewer)
    }

    @Test
    fun `draft sales left short by the smaller quantity are blocking rows`() {
        givenPassingRevisionWithReplay(ReplayResult(emptyList(), emptyList()))
        `when`(
            reservationShortfallChecker.shortfallAfterPendingChange(
                locationProductId, ExactQuantity.ofStorage(BigDecimal("-2")), quantityBreakdown
            )
        ).thenReturn(
            ReservationShortfall(
                listOf(BlockingProblem("SAL000420 (draft)", "Draft sale holding 9 pcs of Sugar.", "Remove it.")),
                "Sugar", ExactQuantity.ofStorage(BigDecimal("8")), ExactQuantity.ofStorage(BigDecimal("10"))
            )
        )

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)

        assertEquals(listOf("SAL000420 (draft)"), assessment.blockingProblems.map { it.documentReference })
    }

    @Test
    fun `reservations are not checked while a replay shortfall already blocks the save`() {
        givenPassingRevisionWithReplay(
            ReplayResult(emptyList(), listOf(BlockingProblem("SAL1", "Sale that took 9 pcs.", "Enter more.")))
        )

        val assessment = openingStockRevisionAssessor.assess(openingStockRevisionRequest)

        assertEquals(listOf("SAL1"), assessment.blockingProblems.map { it.documentReference })
        verifyNoInteractions(reservationShortfallChecker)
    }
}
