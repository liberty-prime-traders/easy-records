package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import app.myliberty.easy_records.locations.business.retail.stock_revision.AdjustmentCostChangeResolver
import app.myliberty.easy_records.locations.business.retail.stock_revision.LayerRevisionAssessment
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessment
import app.myliberty.easy_records.locations.business.retail.stock_revision.OpeningStockRevisionAssessor
import app.myliberty.easy_records.locations.business.retail.stock_revision.ReplayResult
import app.myliberty.easy_records.locations.business.retail.stock_revision.ValidatedOpeningStockRevision
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.BlockingProblem
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.ExactQuantity
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class OpeningStockRevisionPreviewerTest {

    private val openingStockId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(unitId, "pcs", 1L, unitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))), unitId
    )
    private val openingStockRevisionAssessor = mock(OpeningStockRevisionAssessor::class.java)
    private val adjustmentCostChangeResolver = mock(AdjustmentCostChangeResolver::class.java)
    private val openingStockRevisionPreviewer =
        OpeningStockRevisionPreviewer(openingStockRevisionAssessor, adjustmentCostChangeResolver)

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
        locationProductId = UUID.randomUUID(),
        stockEntryBeingRevisedId = UUID.randomUUID(),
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

    private fun givenAcceptedAssessment(replayProblems: List<BlockingProblem> = emptyList()) {
        `when`(openingStockRevisionAssessor.assess(openingStockRevisionRequest)).thenReturn(
            OpeningStockRevisionAssessment(
                validatedOpeningStockRevision,
                LayerRevisionAssessment(
                    quantityBreakdown,
                    ReplayResult(emptyList(), replayProblems),
                    null,
                    UUID.randomUUID(),
                    validatedOpeningStockRevision.replacementStorageQuantity,
                )
            )
        )
    }

    @Test
    fun `a rejected request is shown as a blocking row with no summary and no ledger entries`() {
        val rejectionProblem = BlockingProblem("OPST000001", "There is nothing to revise.", "Change a figure.")
        `when`(openingStockRevisionAssessor.assess(openingStockRevisionRequest))
            .thenReturn(OpeningStockRevisionAssessment(null, null, listOf(rejectionProblem)))

        val preview = openingStockRevisionPreviewer.preview(openingStockRevisionRequest)

        assertEquals(listOf("OPST000001"), preview.transactions.map { it.documentReference })
        assertEquals(openingStockId, preview.openingStockId)
        assertEquals("", preview.changeSummary)
        assertTrue(preview.ledgerEntries.isEmpty())
        assertTrue(preview.blocksSave)
    }

    @Test
    fun `a revision with nothing affected has a before and after summary and does not block the save`() {
        givenAcceptedAssessment()

        val preview = openingStockRevisionPreviewer.preview(openingStockRevisionRequest)

        assertTrue(preview.transactions.isEmpty())
        assertTrue(preview.changeSummary.contains(" becomes "))
        assertFalse(preview.blocksSave)
    }

    @Test
    fun `a changed total value previews the opening balance entry`() {
        givenAcceptedAssessment()

        val preview = openingStockRevisionPreviewer.preview(openingStockRevisionRequest)

        assertEquals(1, preview.ledgerEntries.size)
    }

    @Test
    fun `no ledger entries are previewed while a replay shortfall blocks the save`() {
        givenAcceptedAssessment(
            replayProblems = listOf(BlockingProblem("SAL1", "Sale that took 9 pcs.", "Enter more."))
        )

        val preview = openingStockRevisionPreviewer.preview(openingStockRevisionRequest)

        assertEquals(listOf("SAL1"), preview.transactions.map { it.documentReference })
        assertTrue(preview.ledgerEntries.isEmpty())
        assertTrue(preview.blocksSave)
    }
}
