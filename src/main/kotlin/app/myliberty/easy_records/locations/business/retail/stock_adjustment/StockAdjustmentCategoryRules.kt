package app.myliberty.easy_records.locations.business.retail.stock_adjustment

import app.myliberty.easy_records.locations.business.retail.stock.api.StockAdjustmentCategory
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount

data class StockAdjustmentLedgerAccounts(val debit: SystemAccount, val credit: SystemAccount)

object StockAdjustmentCategoryRules {

    fun fixedDirection(category: StockAdjustmentCategory): StockDirection? = when (category) {
        StockAdjustmentCategory.INTERNAL_USE -> StockDirection.DECREASE
        StockAdjustmentCategory.OPENING_STOCK, StockAdjustmentCategory.FREE_GOODS -> StockDirection.INCREASE
        StockAdjustmentCategory.OTHER -> null
    }

    fun displayName(category: StockAdjustmentCategory): String = when (category) {
        StockAdjustmentCategory.INTERNAL_USE -> "Internal Use"
        StockAdjustmentCategory.OPENING_STOCK -> "Opening Stock"
        StockAdjustmentCategory.FREE_GOODS -> "Free Goods"
        StockAdjustmentCategory.OTHER -> "Other"
    }

    fun allowedDirections(category: StockAdjustmentCategory): List<StockDirection> =
        fixedDirection(category)?.let { listOf(it) } ?: StockDirection.entries

    fun requiresUserSuppliedUnitCost(direction: StockDirection): Boolean = direction == StockDirection.INCREASE

    fun unitCostDirections(category: StockAdjustmentCategory): List<StockDirection> =
        allowedDirections(category).filter(::requiresUserSuppliedUnitCost)

    fun requiresReason(category: StockAdjustmentCategory): Boolean = category == StockAdjustmentCategory.OTHER

    fun requiresNote(category: StockAdjustmentCategory): Boolean = !requiresReason(category)

    fun ledgerAccounts(category: StockAdjustmentCategory, direction: StockDirection): StockAdjustmentLedgerAccounts =
        when (category) {
            StockAdjustmentCategory.INTERNAL_USE ->
                StockAdjustmentLedgerAccounts(SystemAccount.INTERNAL_USE_EXPENSE, SystemAccount.INVENTORY)
            StockAdjustmentCategory.OPENING_STOCK ->
                StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.OPENING_BALANCE_EQUITY)
            StockAdjustmentCategory.FREE_GOODS ->
                StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.FREE_GOODS_RECEIVED)
            StockAdjustmentCategory.OTHER -> when (direction) {
                StockDirection.DECREASE ->
                    StockAdjustmentLedgerAccounts(SystemAccount.SHRINKAGE_AND_LOSSES, SystemAccount.INVENTORY)
                StockDirection.INCREASE ->
                    StockAdjustmentLedgerAccounts(SystemAccount.INVENTORY, SystemAccount.SHRINKAGE_AND_LOSSES)
            }
        }
}
