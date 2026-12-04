package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import app.myliberty.easy_records.organizations.business.core.fiscal_period.api.FiscalPeriodService
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class SaleFiscalPeriodGuard(
    private val fiscalPeriodService: FiscalPeriodService,
) {

    fun requireOpenForDate(date: LocalDate) {
        if (fiscalPeriodService.findOpenForDate(date) == null) {
            throw SaleFailure(
                SaleFailureCode.Sale.NO_OPEN_FISCAL_PERIOD,
                "No open fiscal period for date $date"
            )
        }
    }
}
