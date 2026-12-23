package app.myliberty.easy_records.cross_tier.core.expense

import app.myliberty.easy_records.util.enums.HasCode

enum class ExpenseSourceType(override val code: String) : HasCode {
    PURCHASE("PUR"),
    SALE("SAL"),
    STOCK_TRANSFER("TRF"),
    STOCK_COUNT("SCNT"),
    WAGES("WAG"),
    ADHOC("ADH");

    fun batchDescriptionLabel(): String = when (this) {
        PURCHASE -> "Purchase"
        SALE -> "Sale"
        STOCK_TRANSFER -> "Stock transfer"
        STOCK_COUNT -> "Stock count"
        WAGES -> "Wages"
        ADHOC -> "Expenses"
    }
}
