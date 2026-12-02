package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleCostRestater
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleLineCostChange
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentCostChange
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentCostRestater
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import org.junit.jupiter.api.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.UUID

class ConsumerCostRestatementPropagatorTest {

    private val saleCostRestater = mock(SaleCostRestater::class.java)
    private val stockAdjustmentCostRestater = mock(StockAdjustmentCostRestater::class.java)
    private val saleCostRestatementHandlerForKafka = mock(SaleCostRestatementHandlerForKafka::class.java)
    private val stockAdjustmentRestatementHandlerForKafka =
        mock(StockAdjustmentRestatementHandlerForKafka::class.java)
    private val consumerCostRestatementPropagator = ConsumerCostRestatementPropagator(
        saleCostRestater,
        stockAdjustmentCostRestater,
        saleCostRestatementHandlerForKafka,
        stockAdjustmentRestatementHandlerForKafka,
    )

    private val stockRevision = StockRevisionEntity(
        sourceType = StockRevisionSourceType.DELIVERY_LINE,
        sourceReferenceNumber = "DELN2",
        revisedStockEntryId = UUID.randomUUID(),
        replacementStockEntryId = UUID.randomUUID(),
        reason = "Miscounted",
    )

    private fun costChange(
        movementType: MovementType,
        documentReference: String,
        detailReference: String?,
        oldCost: String,
        newCost: String
    ) = ConsumerCostChange(movementType, documentReference, detailReference, BigDecimal(oldCost), BigDecimal(newCost))

    @Test
    fun `only the sales and adjustments whose cost moved are restated, sales first, each followed by its event`() {
        val consumerCostChanges = listOf(
            costChange(MovementType.SALE, "SAL1", "SALL1", "40.00", "48.00"),
            costChange(MovementType.SALE, "SAL2", "SALL2", "10.00", "10.00"),
            costChange(MovementType.STOCK_ADJUSTMENT_DECREASE, "ADJ1", null, "6.00", "5.00"),
            costChange(MovementType.STOCK_ADJUSTMENT_DECREASE, "ADJ1", null, "4.00", "4.00"),
            costChange(MovementType.STOCK_ADJUSTMENT_DECREASE, "ADJ2", null, "3.00", "3.00"),
        )

        consumerCostRestatementPropagator.propagate(
            StockRevisionOutcome(stockRevision, consumerCostChanges)
        )

        val ordered = inOrder(
            saleCostRestater,
            saleCostRestatementHandlerForKafka,
            stockAdjustmentCostRestater,
            stockAdjustmentRestatementHandlerForKafka
        )
        ordered.verify(saleCostRestater).restate(
            listOf(SaleLineCostChange("SALL1", BigDecimal("40.00"), BigDecimal("48.00")))
        )
        ordered.verify(saleCostRestatementHandlerForKafka).publish(stockRevision, consumerCostChanges)
        ordered.verify(stockAdjustmentCostRestater).restate(
            listOf(StockAdjustmentCostChange("ADJ1", BigDecimal("10.00"), BigDecimal("9.00")))
        )
        ordered.verify(stockAdjustmentRestatementHandlerForKafka).publish(stockRevision, consumerCostChanges)
    }
}
