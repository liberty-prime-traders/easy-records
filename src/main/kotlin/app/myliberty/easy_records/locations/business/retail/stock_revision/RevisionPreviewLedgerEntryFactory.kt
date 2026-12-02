package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionPreviewLedgerEntryDto
import app.myliberty.easy_records.locations.business.retail.stock_revision.api.RevisionPreviewLedgerLineDto
import app.myliberty.easy_records.organizations.business.core.account.api.EntryType
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerEntryRequest
import app.myliberty.easy_records.util.ui_models.BalanceEffect

object RevisionPreviewLedgerEntryFactory {

    fun entryOf(
        source: String,
        description: String,
        ledgerEntryRequests: List<LedgerEntryRequest>
    ): RevisionPreviewLedgerEntryDto? {
        if (ledgerEntryRequests.isEmpty()) return null
        return RevisionPreviewLedgerEntryDto(
            source = source,
            description = description,
            lines = ledgerEntryRequests.map { ledgerEntryRequest ->
                val account = accountOf(ledgerEntryRequest.accountCode)
                val amount = ledgerEntryRequest.amount.toBigDecimal()
                val changeToAccount = account.type.amountInNormalDirection(ledgerEntryRequest.entryType, amount)
                val changeText = if (changeToAccount.signum() > 0) "increases" else "decreases"
                RevisionPreviewLedgerLineDto(
                    accountText = "${account.accountName} ($changeText)",
                    debit = amount.takeIf { ledgerEntryRequest.entryType == EntryType.DEBIT },
                    credit = amount.takeIf { ledgerEntryRequest.entryType == EntryType.CREDIT },
                    balanceEffect = BalanceEffect.ofChange(changeToAccount, account.type.balanceEffect()),
                )
            }
        )
    }

    private fun accountOf(accountCode: String): SystemAccount = SystemAccount.entries.first { it.code == accountCode }
}
