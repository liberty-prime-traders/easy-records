package app.myliberty.easy_records.locations.business.retail.stock_revision.api

import app.myliberty.easy_records.util.ui_models.BalanceEffect
import java.math.BigDecimal

// accountText names the account and what the line does to its own balance, such as "Trade Payables (decreases)".
// balanceEffect is what that does to the business: a liability that decreases adds, an asset that decreases subtracts.
data class RevisionPreviewLedgerLineDto(
    val accountText: String,
    val debit: BigDecimal?,
    val credit: BigDecimal?,
    val balanceEffect: BalanceEffect,
)
