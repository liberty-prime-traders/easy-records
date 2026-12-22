package app.myliberty.easy_records.organizations.business.core.tax_rate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

class TaxRateCoverageTest {

    private val fromDate = LocalDate.of(2030, 3, 1)

    @Test
    fun `an open-ended rate in force on the date covers every later day`() {
        val openRate = rate(fromDate.minusDays(10), null)

        assertEquals(TaxRateCoverageResult.CoveredWithoutEnd, TaxRateCoverage.coverageFrom(listOf(openRate), fromDate))
    }

    @Test
    fun `rates that follow each other without a gap and end open cover every later day`() {
        val firstRate = rate(fromDate.minusDays(10), fromDate.plusDays(30))
        val secondRate = rate(fromDate.plusDays(31), null)

        assertEquals(
            TaxRateCoverageResult.CoveredWithoutEnd,
            TaxRateCoverage.coverageFrom(listOf(secondRate, firstRate), fromDate)
        )
    }

    @Test
    fun `a gap between two rates is reported at its first day`() {
        val firstRate = rate(fromDate.minusDays(10), fromDate.plusDays(30))
        val secondRate = rate(fromDate.plusDays(91), null)

        assertEquals(
            gapStartingOn(fromDate.plusDays(31)),
            TaxRateCoverage.coverageFrom(listOf(firstRate, secondRate), fromDate)
        )
    }

    @Test
    fun `a last rate that ends leaves the day after it uncovered`() {
        val endingRate = rate(fromDate.minusDays(10), fromDate.plusDays(30))

        assertEquals(gapStartingOn(fromDate.plusDays(31)), TaxRateCoverage.coverageFrom(listOf(endingRate), fromDate))
    }

    @Test
    fun `a rate that starts after the date leaves the date itself uncovered`() {
        val laterRate = rate(fromDate.plusDays(5), null)

        assertEquals(gapStartingOn(fromDate), TaxRateCoverage.coverageFrom(listOf(laterRate), fromDate))
    }

    @Test
    fun `no rates leave the date uncovered`() {
        assertEquals(gapStartingOn(fromDate), TaxRateCoverage.coverageFrom(emptyList(), fromDate))
    }

    @Test
    fun `a rate that ended before the date is ignored`() {
        val endedRate = rate(fromDate.minusDays(50), fromDate.minusDays(1))
        val openRate = rate(fromDate, null)

        assertEquals(
            TaxRateCoverageResult.CoveredWithoutEnd,
            TaxRateCoverage.coverageFrom(listOf(endedRate, openRate), fromDate)
        )
    }

    private fun gapStartingOn(date: LocalDate) = TaxRateCoverageResult.GapStartingOn(date)

    private fun rate(startDate: LocalDate, endDate: LocalDate?) = TaxRateEntity(
        orgJurisdictionTaxTypeId = UUID.randomUUID(),
        orgTaxTypeCategoryId = UUID.randomUUID(),
        name = "Levy",
        taxIsBilledToCustomerSeparately = false,
        taxIsIncludedInTaxableAmount = true,
        startDate = startDate,
        endDate = endDate
    )
}
