package app.myliberty.easy_records.organizations.business.core.tax_rate

import java.time.LocalDate

object TaxRateCoverage {

    fun coverageFrom(taxRateEntities: Collection<TaxRateEntity>, fromDate: LocalDate): TaxRateCoverageResult {
        var nextDayToCover = fromDate
        for (taxRateEntity in taxRateEntities.sortedBy { it.startDate }) {
            if (!taxRateEntity.isInForceOn(nextDayToCover)) continue
            val lastDayInForce = taxRateEntity.endDate ?: return TaxRateCoverageResult.CoveredWithoutEnd
            nextDayToCover = lastDayInForce.plusDays(1)
        }
        return TaxRateCoverageResult.GapStartingOn(nextDayToCover)
    }
}
