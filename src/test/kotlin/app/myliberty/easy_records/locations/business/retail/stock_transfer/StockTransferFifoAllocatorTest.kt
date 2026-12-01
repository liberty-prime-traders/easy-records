package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferFifoAllocatorTest {

    @Test
    fun `a product with no stock entries cannot be allocated and the refusal names the product`() {
        val dispatchId = UUID.randomUUID()
        val locationProductId = UUID.randomUUID()
        val pieceId = UUID.randomUUID()
        val draftLine = StockTransferDraftLineEntity(
            stockTransferDispatchId = dispatchId,
            locationProductId = locationProductId,
            userProvidedQuantity = BigDecimal("3.0000"),
            unitId = pieceId,
            storageUnitsPerUserProvidedUnit = 1L
        )
        val breakdown = QuantityBreakdown.forBaseUnit(
            listOf(BreakdownUnit(pieceId, "Piece", 1L, pieceId, OffsetDateTime.now())), pieceId
        )

        val refusal = assertThrows(LibertyGenericException::class.java) {
            StockTransferFifoAllocator.allocateDispatchLines(
                dispatchId = dispatchId,
                draftLines = listOf(draftLine),
                fifoEntriesByProduct = emptyMap(),
                orgProductIdByLocationProductId = mapOf(locationProductId to UUID.randomUUID()),
                quantityBreakdownByLocationProductId = mapOf(locationProductId to breakdown),
                productLabelByLocationProductId = mapOf(locationProductId to "Rice")
            )
        }

        assertTrue(refusal.message.startsWith("Insufficient stock for Rice. Available:"), refusal.message)
    }
}
