package app.myliberty.easy_records.organizations.business.core.account_selection.api

import app.myliberty.easy_records.organizations.business.core.account.AccountDto
import app.myliberty.easy_records.organizations.business.core.account.api.AccountSelectionCandidate
import app.myliberty.easy_records.organizations.business.core.account.api.AccountType
import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import app.myliberty.easy_records.organizations.business.core.account_selection.AccountTreeBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime
import java.util.UUID

class AccountSelectionRuleMessagesTest {

    private val systemAccountDtos = SystemAccount.entries.map {
        accountDto(it.code, it.type, it.parent?.code, accountIsSystemMaintained = true)
    }

    @Test
    fun `every rule names the account it picks`() {
        assertEquals(
            mapOf(
                AccountSelectionRule.PAYMENT_METHOD to "Payment method account",
                AccountSelectionRule.FUND_MOVEMENT to "Fund movement account",
                AccountSelectionRule.LOAN to "Loan account",
                AccountSelectionRule.TAX_PAYABLE to "Payable tax account",
                AccountSelectionRule.TAX_RECOVERABLE to "Recoverable tax account",
                AccountSelectionRule.MANUAL_JOURNAL to "Manual journal account",
                AccountSelectionRule.EXPENSE_TYPE to "Expense account"
            ),
            AccountSelectionRule.entries.associateWith { it.accountDescription }
        )
    }

    @Test
    fun `a parent account is refused by every rule because only leaves take postings`() {
        val candidates = candidatesOf()

        AccountSelectionRule.entries.forEach { rule ->
            val reason = rule.rejectionReason(candidates.single { it.code == SystemAccount.EXPENSES.code })
            assertTrue(
                reason!!.endsWith("has child accounts; ${rule.accountDescription} must be a leaf account"),
                "$rule gave: $reason"
            )
        }
    }

    @Test
    fun `a money holding rule refuses an account that is not an asset`() {
        val orgLiability = accountDto("002.004", AccountType.LIABILITY, null)

        assertEquals(
            "Payment method account must be of type Asset",
            AccountSelectionRule.PAYMENT_METHOD.rejectionReason(candidateOf(orgLiability))
        )
    }

    @Test
    fun `a money holding rule refuses an org asset with no parent`() {
        val orgRootAsset = accountDto("001.003", AccountType.ASSET, null)

        assertEquals(
            "Fund movement account has no parent: 001.003",
            AccountSelectionRule.FUND_MOVEMENT.rejectionReason(candidateOf(orgRootAsset))
        )
    }

    @Test
    fun `a money holding rule refuses a child of a system account other than Digital Payments`() {
        val taxRecoverableChild = accountDto("001.001.004.001", AccountType.ASSET, SystemAccount.TAX_RECOVERABLE.code)

        assertEquals(
            "System-defined loan account must be a direct child of Digital Payments",
            AccountSelectionRule.LOAN.rejectionReason(candidateOf(taxRecoverableChild))
        )
    }

    @Test
    fun `an org defined payable tax account must be a liability`() {
        val orgAsset = accountDto("001.003", AccountType.ASSET, null)

        assertEquals(
            "Org-defined payable tax account must be of type Liability",
            AccountSelectionRule.TAX_PAYABLE.rejectionReason(candidateOf(orgAsset))
        )
    }

    @Test
    fun `an org defined recoverable tax account must be an asset`() {
        val orgLiability = accountDto("002.004", AccountType.LIABILITY, null)

        assertEquals(
            "Org-defined recoverable tax account must be of type Asset",
            AccountSelectionRule.TAX_RECOVERABLE.rejectionReason(candidateOf(orgLiability))
        )
    }

    @Test
    fun `a tax account with no parent is refused`() {
        val orgRootLiability = accountDto("002.004", AccountType.LIABILITY, null)

        assertEquals(
            "Payable tax account has no parent: 002.004",
            AccountSelectionRule.TAX_PAYABLE.rejectionReason(candidateOf(orgRootLiability))
        )
    }

    @Test
    fun `a tax account under the wrong parent names the parent it must sit under`() {
        val orgLiability = accountDto("002.004", AccountType.LIABILITY, null)
        val orgLiabilityChild = accountDto("002.004.001", AccountType.LIABILITY, orgLiability.code)
        val misplacedAsset = accountDto("001.001.005.001", AccountType.ASSET, SystemAccount.DIGITAL_PAYMENTS.code)
        val candidates = candidatesOf(orgLiability, orgLiabilityChild, misplacedAsset)

        assertEquals(
            "Payable tax account must be under the TAX_PAYABLE parent account",
            AccountSelectionRule.TAX_PAYABLE.rejectionReason(candidates.single { it.code == orgLiabilityChild.code })
        )
        assertEquals(
            "Recoverable tax account must be under the TAX_RECOVERABLE parent account",
            AccountSelectionRule.TAX_RECOVERABLE.rejectionReason(candidates.single { it.code == misplacedAsset.code })
        )
    }

    @Test
    fun `a manual journal accepts only the listed system accounts`() {
        val candidates = candidatesOf()

        assertNull(AccountSelectionRule.MANUAL_JOURNAL.rejectionReason(candidates.single { it.code == SystemAccount.RENT_EXPENSE.code }))
        assertEquals(
            "Account ${SystemAccount.CASH.code} can't be used in a manual journal.",
            AccountSelectionRule.MANUAL_JOURNAL.rejectionReason(candidates.single { it.code == SystemAccount.CASH.code })
        )
    }

    @Test
    fun `an expense type refuses a non expense account and a reserved one with their reasons`() {
        val candidates = candidatesOf()
        val cash = candidates.single { it.code == SystemAccount.CASH.code }
        val wages = candidates.single { it.code == SystemAccount.WAGES_EXPENSE.code }

        assertEquals("${cash.label} is not an expense account", AccountSelectionRule.EXPENSE_TYPE.rejectionReason(cash))
        assertEquals(
            "${wages.label} is reserved for system flows and cannot back an expense type",
            AccountSelectionRule.EXPENSE_TYPE.rejectionReason(wages)
        )
    }

    @Test
    fun `the tree leaves out an inactive root and everything below it`() {
        val inactiveRoot = accountDto("005.100", AccountType.EXPENSE, null, accountIsActive = false)
        val childOfInactiveRoot = accountDto("005.100.001", AccountType.EXPENSE, inactiveRoot.code)

        val expenseTree = AccountTreeBuilder.build(candidatesOf(inactiveRoot, childOfInactiveRoot), AccountSelectionRule.EXPENSE_TYPE)

        assertTrue(expenseTree.none { it.key == inactiveRoot.code })
        assertTrue(expenseTree.none { it.children.any { child -> child.key == childOfInactiveRoot.code } })
    }

    private fun candidatesOf(vararg orgAccountDtos: AccountDto): List<AccountSelectionCandidate> =
        AccountSelectionCandidate.fromAccounts(systemAccountDtos + orgAccountDtos)

    private fun candidateOf(orgAccountDto: AccountDto): AccountSelectionCandidate =
        candidatesOf(orgAccountDto).single { it.code == orgAccountDto.code }

    private fun accountDto(
        code: String,
        accountType: AccountType,
        parentAccountCode: String?,
        accountIsSystemMaintained: Boolean = false,
        accountIsActive: Boolean = true
    ) = AccountDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        code = code,
        name = code,
        accountType = accountType,
        currencyCode = "USD",
        accountIsActive = accountIsActive,
        accountIsSystemMaintained = accountIsSystemMaintained,
        parentAccountCode = parentAccountCode
    )
}
