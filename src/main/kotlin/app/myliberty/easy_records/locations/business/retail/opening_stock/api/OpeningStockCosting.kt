package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import app.myliberty.easy_records.util.business.Decimals
import java.math.BigDecimal

object OpeningStockCosting {

    /** Unit cost is per cost unit, so the quantity goes to storage units first and the division rounds once;
     * converting the cost into the quantity unit would round at scale 4. */
    fun totalCostOf(
        userProvidedQuantity: BigDecimal,
        storageUnitsPerUserProvidedUnit: Long,
        unitCost: BigDecimal,
        storageUnitsPerCostUnit: Long,
    ): BigDecimal = Decimals.MoneyScale.divide(
        userProvidedQuantity.multiply(BigDecimal(storageUnitsPerUserProvidedUnit)).multiply(unitCost),
        BigDecimal(storageUnitsPerCostUnit)
    )
}
