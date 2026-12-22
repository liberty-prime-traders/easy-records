package app.myliberty.easy_records.organizations.business.core.tax_rate

import java.time.LocalDate

sealed interface TaxRateCoverageResult {

    data object CoveredWithoutEnd : TaxRateCoverageResult

    data class GapStartingOn(val firstUncoveredDate: LocalDate) : TaxRateCoverageResult
}
