package app.myliberty.easy_records.locations.business.retail.stock_adjustment

import app.myliberty.easy_records.locations.business.retail.stock.api.StockAdjustmentCategory
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StockAdjustmentCategoryRulesTest {

    @Test
    fun `each category posts to its fixed account pair and other flips with the direction`() {
        val expectedAccountsByCategoryAndDirection = mapOf(
            (StockAdjustmentCategory.INTERNAL_USE to StockDirection.DECREASE) to
                StockAdjustmentLedgerAccounts(SystemAccount.INTERNAL_USE_EXPENSE, SystemAccount.INVENTORY),
            (StockAdjustmentCategory.OPENING_STOCK to StockDirection.INCREASE) to
                StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.OPENING_BALANCE_EQUITY),
            (StockAdjustmentCategory.FREE_GOODS to StockDirection.INCREASE) to
                StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.FREE_GOODS_RECEIVED),
            (StockAdjustmentCategory.OTHER to StockDirection.DECREASE) to
                StockAdjustmentLedgerAccounts(SystemAccount.SHRINKAGE_AND_LOSSES, SystemAccount.INVENTORY),
            (StockAdjustmentCategory.OTHER to StockDirection.INCREASE) to
                StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.SHRINKAGE_AND_LOSSES)
        )

        expectedAccountsByCategoryAndDirection.forEach { (categoryAndDirection, expectedAccounts) ->
            assertEquals(
                expectedAccounts,
                StockAdjustmentCategoryRules.ledgerAccounts(categoryAndDirection.first, categoryAndDirection.second),
                categoryAndDirection.toString()
            )
        }
    }

    @Test
    fun `only other leaves the direction to the caller`() {
        assertEquals(
            setOf(StockAdjustmentCategory.OTHER),
            StockAdjustmentCategory.entries.filter { StockAdjustmentCategoryRules.fixedDirection(it) == null }.toSet()
        )
    }

    @Test
    fun `a unit cost is asked for exactly on increases, including the increase side of other`() {
        assertEquals(listOf(StockDirection.INCREASE), StockAdjustmentCategoryRules.unitCostDirections(StockAdjustmentCategory.OTHER))
        assertEquals(listOf(StockDirection.INCREASE), StockAdjustmentCategoryRules.unitCostDirections(StockAdjustmentCategory.FREE_GOODS))
        assertEquals(emptyList<StockDirection>(), StockAdjustmentCategoryRules.unitCostDirections(StockAdjustmentCategory.INTERNAL_USE))
    }

    @Test
    fun `a fixed category allows only its direction and other allows both`() {
        assertEquals(listOf(StockDirection.DECREASE), StockAdjustmentCategoryRules.allowedDirections(StockAdjustmentCategory.INTERNAL_USE))
        assertEquals(listOf(StockDirection.INCREASE), StockAdjustmentCategoryRules.allowedDirections(StockAdjustmentCategory.OPENING_STOCK))
        assertEquals(listOf(StockDirection.INCREASE), StockAdjustmentCategoryRules.allowedDirections(StockAdjustmentCategory.FREE_GOODS))
        assertEquals(StockDirection.entries.toList(), StockAdjustmentCategoryRules.allowedDirections(StockAdjustmentCategory.OTHER))
    }
}
