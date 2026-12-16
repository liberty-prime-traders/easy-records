package app.myliberty.easy_records.cross_tier.core.expense

import app.myliberty.easy_records.organizations.business.core.account.api.SystemAccount
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactType
import app.myliberty.easy_records.organizations.business.core.expense_type.api.SystemExpenseType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExpenseSourceTypeTest {

    @Test
    fun `stock count source uses the stock count batch label`() {
        assertEquals("SCNT", ExpenseSourceType.STOCK_COUNT.code)
        assertEquals("Stock count", ExpenseSourceType.STOCK_COUNT.batchDescriptionLabel())
    }

    @Test
    fun `count labour is limited to service providers and stock counts`() {
        val countLabour = SystemExpenseType.COUNT_LABOUR

        assertEquals("CL", countLabour.code)
        assertEquals(SystemAccount.OTHER_OPERATING_EXPENSES, countLabour.expenseAccount)
        assertEquals(setOf(ContactType.SERVICE_PROVIDER), countLabour.eligiblePayeeTypes)
        assertEquals(setOf(ExpenseSourceType.STOCK_COUNT), countLabour.eligibleSourceTypes)
        assertTrue(countLabour.displayName.isNotBlank())
    }
}
