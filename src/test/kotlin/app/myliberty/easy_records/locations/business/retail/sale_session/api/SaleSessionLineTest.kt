package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductLineWithPrice
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.LineQuantities
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine

class SaleSessionLineTest {

    private val pricePerBale = BigDecimal("1000.00")

    private fun lineTotal(
        defaultSalePrice: BigDecimal,
        userProvidedQuantity: BigDecimal,
        storageUnitsPerUserProvidedUnit: Long,
        storageUnitsPerBaseUnit: Long
    ): BigDecimal = SaleSessionLine.lineTotal(
        defaultSalePrice,
        LineQuantities(userProvidedQuantity, storageUnitsPerUserProvidedUnit, storageUnitsPerBaseUnit)
    )

    @Test
    fun `1 bale and 18 pieces of a product priced 1000 per bale both total 1000`() {
        assertEquals(BigDecimal("1000.00"), lineTotal(pricePerBale, BigDecimal("1"), 18L, 18L))
        assertEquals(BigDecimal("1000.00"), lineTotal(pricePerBale, BigDecimal("18"), 1L, 18L))
    }

    @Test
    fun `the unit price derived from the total on the pieces line is 55 point 5556`() {
        val lineTotal = lineTotal(pricePerBale, BigDecimal("18"), 1L, 18L)
        val line = object : ProductLineWithPrice {
            override val lineKey = UUID.randomUUID()
            override val locationProductId = UUID.randomUUID()
            override val userProvidedQuantity = BigDecimal("18")
            override val lineTotal = lineTotal
        }

        assertEquals(BigDecimal("55.5556"), line.unitPrice)
    }

    @Test
    fun `a base unit line is price times quantity with no ratio and one rounding`() {
        assertEquals(BigDecimal("30.85"), lineTotal(BigDecimal("12.34"), BigDecimal("2.50"), 1L, 1L))
        assertEquals(BigDecimal("3.33"), lineTotal(BigDecimal("10"), BigDecimal("0.3333"), 1L, 1L))
    }

    @Test
    fun `a fractional bale is priced exactly through the ratio`() {
        assertEquals(BigDecimal("250.00"), lineTotal(pricePerBale, BigDecimal("0.25"), 18L, 18L))
        assertEquals(BigDecimal("250.00"), lineTotal(pricePerBale, BigDecimal("4.5"), 1L, 18L))
    }

    @Test
    fun `a half cent total rounds up to the cent`() {
        assertEquals(BigDecimal("3.13"), lineTotal(BigDecimal("3.125"), BigDecimal("1"), 1L, 1L))
        assertEquals(BigDecimal("15.63"), lineTotal(BigDecimal("150.00"), BigDecimal("5"), 1L, 48L))
    }
}
