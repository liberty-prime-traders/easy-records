package app.myliberty.easy_records.organizations.business.core.fiscal_period

import app.myliberty.easy_records.organizations.business.core.accounting_config.api.FiscalPeriodCycle
import app.myliberty.easy_records.organizations.business.core.accounting_config.api.OrgAccountingConfigDto
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale
import java.util.UUID

class FiscalPeriodNameGeneratorTest {

    private val originalLocale = Locale.getDefault()

    // The month pattern follows the default locale; the names asserted here are English.
    @BeforeEach
    fun useEnglishLocale() = Locale.setDefault(Locale.ENGLISH)

    @AfterEach
    fun restoreLocale() = Locale.setDefault(originalLocale)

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
    fun `stub name shows the start month and year`() {
        assertEquals("Stub Mar 2026", FiscalPeriodNameGenerator.stubName(LocalDate.of(2026, 3, 15)))
    }

    @Test
    fun `monthly period is named by month and year`() {
        assertEquals("Mar 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 3, 1), accountingConfig(FiscalPeriodCycle.MONTHLY)))
    }

    @Test
    fun `quarterly period is numbered within the fiscal year`() {
        assertEquals("Q2 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 4, 1), accountingConfig(FiscalPeriodCycle.QUARTERLY)))
    }

    @Test
    fun `quarterly numbering starts at the fiscal year start month and is labelled by the year it starts in`() {
        val juneYearEndConfig = accountingConfig(FiscalPeriodCycle.QUARTERLY, fiscalYearEndMonth = 6)

        assertEquals("Q2 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 10, 1), juneYearEndConfig))
    }

    @Test
    fun `semi annual period is numbered by half`() {
        assertEquals("H2 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 7, 1), accountingConfig(FiscalPeriodCycle.SEMI_ANNUAL)))
    }

    @Test
    fun `annual period is named by fiscal year`() {
        assertEquals("FY 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 1, 1), accountingConfig(FiscalPeriodCycle.ANNUAL)))
    }

    @Test
    fun `weekly periods are numbered from the first week start of the fiscal year`() {
        val weeklyConfig = accountingConfig(FiscalPeriodCycle.WEEKLY)

        assertEquals("W01 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 1, 5), weeklyConfig))
        assertEquals("W02 2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 1, 12), weeklyConfig))
    }

    @Test
    fun `four four five periods are numbered through the fiscal year`() {
        val fourFourFiveConfig = accountingConfig(FiscalPeriodCycle.FOUR_FOUR_FIVE)

        assertEquals("P01 FY2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 1, 1), fourFourFiveConfig))
        assertEquals("P02 FY2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 2, 2), fourFourFiveConfig))
        assertEquals("P03 FY2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 3, 2), fourFourFiveConfig))
        assertEquals("P04 FY2026", FiscalPeriodNameGenerator.generate(LocalDate.of(2026, 4, 6), fourFourFiveConfig))
    }
}
