package app.myliberty.easy_records.locations.business.retail.sale_activity

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFiscalPeriodGuard
import app.myliberty.easy_records.organizations.business.core.fiscal_period.api.FiscalPeriodService
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.UUID

class SaleFiscalPeriodGuardTest {

    private val fiscalPeriodService = mock(FiscalPeriodService::class.java)
    private val saleFiscalPeriodGuard = SaleFiscalPeriodGuard(fiscalPeriodService)
    private val date = LocalDate.parse("2026-03-01")

    @Test
    fun `a date inside an open period passes`() {
        `when`(fiscalPeriodService.findOpenForDate(date)).thenReturn(UUID.randomUUID())

        assertDoesNotThrow { saleFiscalPeriodGuard.requireOpenForDate(date) }
    }

    @Test
    fun `a date with no open period is a sale failure that the activity log can name`() {
        `when`(fiscalPeriodService.findOpenForDate(date)).thenReturn(null)

        val saleFailure = assertThrows(SaleFailure::class.java) { saleFiscalPeriodGuard.requireOpenForDate(date) }

        assertEquals(SaleFailureCode.Sale.NO_OPEN_FISCAL_PERIOD, saleFailure.code)
        assertEquals("No open fiscal period for date 2026-03-01", saleFailure.message)
    }
}
