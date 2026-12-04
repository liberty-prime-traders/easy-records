package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class OpeningStockCostingTest {

    @Test
    fun `the total is the cost per cost unit times the quantity in cost units`() {
        val totalCost = OpeningStockCosting.totalCostOf(BigDecimal("2"), 12L, BigDecimal("30.00"), 12L)

        assertEquals(BigDecimal("60.00"), totalCost)
    }

    @Test
    fun `a cost priced per a larger unit than the quantity divides once at money scale`() {
        val totalCost = OpeningStockCosting.totalCostOf(BigDecimal("5"), 1L, BigDecimal("120.00"), 12L)

        assertEquals(BigDecimal("50.00"), totalCost)
    }

    @Test
    fun `the division rounds half up at money scale`() {
        val totalCost = OpeningStockCosting.totalCostOf(BigDecimal("1"), 1L, BigDecimal("10.00"), 3L)

        assertEquals(BigDecimal("3.33"), totalCost)
    }
}
