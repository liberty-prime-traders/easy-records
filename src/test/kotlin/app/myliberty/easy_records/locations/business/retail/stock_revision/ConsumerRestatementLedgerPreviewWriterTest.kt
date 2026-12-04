package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoConsumptionRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.PlannedTake
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.quantity.ExactQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

class ConsumerRestatementLedgerPreviewWriterTest {

    private val unitId = UUID.randomUUID()
    private val locationProductId = UUID.randomUUID()

    private fun plan(movementType: MovementType, documentReference: String, oldCost: String, newCost: String) =
        ConsumerReplayPlan(
            fifoConsumptionRequest = FifoConsumptionRequest(
                locationProductId = locationProductId,
                storageQuantity = ExactQuantity.ofStorage(BigDecimal.ONE),
                userProvidedQuantity = BigDecimal.ONE,
                unitId = unitId,
                storageUnitsPerUserProvidedUnit = 1L,
                movementType = movementType,
                documentReference = documentReference,
                detailReference = "${documentReference}L",
            ),
            plannedTakes = listOf(
                PlannedTake(UUID.randomUUID(), ExactQuantity.ofStorage(BigDecimal.ONE), BigDecimal(newCost))
            ),
            oldCost = BigDecimal(oldCost),
        )

    @Test
    fun `the descriptions name the revised source the caller gives`() {
        val ledgerEntries = ConsumerRestatementLedgerPreviewWriter.write(
            listOf(plan(MovementType.SALE, "SAL1", "40.00", "48.00")), emptyList(), "the opening stock"
        )

        assertEquals(listOf("Sale cost restatement"), ledgerEntries.map { it.source })
        assertTrue(ledgerEntries.single().description.contains("took stock from the opening stock goes from"))
    }

    @Test
    fun `consumers whose cost did not move preview no entries`() {
        val ledgerEntries = ConsumerRestatementLedgerPreviewWriter.write(
            listOf(plan(MovementType.SALE, "SAL1", "40.00", "40.00")), emptyList(), "this delivery"
        )

        assertTrue(ledgerEntries.isEmpty())
    }
}
