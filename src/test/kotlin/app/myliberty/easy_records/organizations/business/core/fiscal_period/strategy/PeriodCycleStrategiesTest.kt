package app.myliberty.easy_records.organizations.business.core.fiscal_period.strategy

import app.myliberty.easy_records.organizations.business.core.accounting_config.api.FiscalPeriodCycle
import app.myliberty.easy_records.organizations.business.core.accounting_config.api.OrgAccountingConfigDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class PeriodCycleStrategiesTest {

    private fun accountingConfig(fiscalPeriodCycle: FiscalPeriodCycle, fiscalYearEndMonth: Int = 12) = OrgAccountingConfigDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        fiscalYearEndMonth = fiscalYearEndMonth,
        fiscalPeriodCycle = fiscalPeriodCycle,
        periodWeekStartDay = DayOfWeek.MONDAY,
        periodPrepDays = 0
    )

    @Test
    fun `annual period runs from the day after the last end to the fiscal year end`() {
        val period = AnnualPeriodStrategy().nextPeriod(LocalDate.of(2025, 12, 31), accountingConfig(FiscalPeriodCycle.ANNUAL))

        assertEquals(PeriodRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)), period)
    }

    @Test
    fun `annual clean start keeps a fiscal year start and otherwise waits for the next one`() {
        val annualConfig = accountingConfig(FiscalPeriodCycle.ANNUAL)

        assertEquals(LocalDate.of(2026, 1, 1), AnnualPeriodStrategy().nextCleanStart(LocalDate.of(2026, 1, 1), annualConfig))
        assertEquals(LocalDate.of(2027, 1, 1), AnnualPeriodStrategy().nextCleanStart(LocalDate.of(2026, 3, 15), annualConfig))
    }

    @Test
    fun `quarterly period spans three calendar months`() {
        val period = QuarterlyPeriodStrategy().nextPeriod(LocalDate.of(2026, 3, 31), accountingConfig(FiscalPeriodCycle.QUARTERLY))

        assertEquals(PeriodRange(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30)), period)
    }

    @Test
    fun `quarterly clean start keeps a quarter start and otherwise waits for the next quarter`() {
        val quarterlyConfig = accountingConfig(FiscalPeriodCycle.QUARTERLY)
        val strategy = QuarterlyPeriodStrategy()

        assertEquals(LocalDate.of(2026, 4, 1), strategy.nextCleanStart(LocalDate.of(2026, 4, 1), quarterlyConfig))
        assertEquals(LocalDate.of(2026, 7, 1), strategy.nextCleanStart(LocalDate.of(2026, 5, 10), quarterlyConfig))
        assertEquals(LocalDate.of(2026, 7, 1), strategy.nextCleanStart(LocalDate.of(2026, 4, 2), quarterlyConfig))
    }

    @Test
    fun `quarterly clean start counts quarters from the fiscal year start month`() {
        val juneYearEndConfig = accountingConfig(FiscalPeriodCycle.QUARTERLY, fiscalYearEndMonth = 6)

        assertEquals(LocalDate.of(2026, 10, 1), QuarterlyPeriodStrategy().nextCleanStart(LocalDate.of(2026, 8, 20), juneYearEndConfig))
    }

    @Test
    fun `semi annual period spans six calendar months`() {
        val period = SemiAnnualPeriodStrategy().nextPeriod(LocalDate.of(2026, 6, 30), accountingConfig(FiscalPeriodCycle.SEMI_ANNUAL))

        assertEquals(PeriodRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31)), period)
    }

    @Test
    fun `semi annual clean start keeps a half start and otherwise waits for the next half`() {
        val semiAnnualConfig = accountingConfig(FiscalPeriodCycle.SEMI_ANNUAL)
        val strategy = SemiAnnualPeriodStrategy()

        assertEquals(LocalDate.of(2026, 7, 1), strategy.nextCleanStart(LocalDate.of(2026, 7, 1), semiAnnualConfig))
        assertEquals(LocalDate.of(2026, 7, 1), strategy.nextCleanStart(LocalDate.of(2026, 3, 10), semiAnnualConfig))
        assertEquals(LocalDate.of(2027, 1, 1), strategy.nextCleanStart(LocalDate.of(2026, 7, 2), semiAnnualConfig))
    }

    @Test
    fun `weekly period starting on a week boundary runs seven days`() {
        val period = WeeklyPeriodStrategy().nextPeriod(LocalDate.of(2026, 3, 1), accountingConfig(FiscalPeriodCycle.WEEKLY))

        assertEquals(PeriodRange(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 8)), period)
    }

    @Test
    fun `weekly period starting mid week runs to the end of the following week`() {
        val period = WeeklyPeriodStrategy().nextPeriod(LocalDate.of(2026, 3, 3), accountingConfig(FiscalPeriodCycle.WEEKLY))

        assertEquals(PeriodRange(LocalDate.of(2026, 3, 4), LocalDate.of(2026, 3, 15)), period)
    }

    @Test
    fun `weekly period is cut to the fiscal year end when fewer than seven days would remain`() {
        val period = WeeklyPeriodStrategy().nextPeriod(LocalDate.of(2026, 12, 20), accountingConfig(FiscalPeriodCycle.WEEKLY))

        assertEquals(PeriodRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31)), period)
    }

    @Test
    fun `weekly clean start is the given date`() {
        assertEquals(
            LocalDate.of(2026, 3, 4),
            WeeklyPeriodStrategy().nextCleanStart(LocalDate.of(2026, 3, 4), accountingConfig(FiscalPeriodCycle.WEEKLY))
        )
    }

    @Test
    fun `four four five first period absorbs the days before the first week start`() {
        val period = FourFourFivePeriodStrategy().nextPeriod(LocalDate.of(2025, 12, 31), accountingConfig(FiscalPeriodCycle.FOUR_FOUR_FIVE))

        assertEquals(PeriodRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1)), period)
    }

    @Test
    fun `four four five periods run four weeks, four weeks, then five weeks`() {
        val fourFourFiveConfig = accountingConfig(FiscalPeriodCycle.FOUR_FOUR_FIVE)
        val strategy = FourFourFivePeriodStrategy()

        assertEquals(PeriodRange(LocalDate.of(2026, 2, 2), LocalDate.of(2026, 3, 1)), strategy.nextPeriod(LocalDate.of(2026, 2, 1), fourFourFiveConfig))
        assertEquals(PeriodRange(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 5)), strategy.nextPeriod(LocalDate.of(2026, 3, 1), fourFourFiveConfig))
    }

    @Test
    fun `four four five clean start is the given date`() {
        assertEquals(
            LocalDate.of(2026, 3, 4),
            FourFourFivePeriodStrategy().nextCleanStart(LocalDate.of(2026, 3, 4), accountingConfig(FiscalPeriodCycle.FOUR_FOUR_FIVE))
        )
    }
}
