package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateEntity
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.support.anyNonNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class TaxRateFetcherActiveRateTest {

    private val taxRateRepository = mock(TaxRateRepository::class.java)
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val taxRateFetcher = TaxRateFetcher(
        taxRateCache = mock(TaxRateCache::class.java),
        taxRateRepository = taxRateRepository,
        taxRateMapper = mock(TaxRateMapper::class.java),
        orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java),
        jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java),
        orgTaxTypeCategoryFetcher = orgTaxTypeCategoryFetcher
    )
    private val calculationDate = LocalDate.of(2026, 6, 15)

    @Test
    fun `each active transaction rate is keyed by its org jurisdiction tax type and keeps its billing flags`() {
        val percentageParentId = UUID.randomUUID()
        val flatParentId = UUID.randomUUID()
        val percentageRate = taxRateEntity(percentageParentId, ratePercentage = BigDecimal("7.50"))
        val flatRate = taxRateEntity(flatParentId, rateFlatAmount = BigDecimal("2.0000"), billedSeparately = true)
        `when`(taxRateRepository.findActiveWholeTransactionRatesByDate(calculationDate))
            .thenReturn(listOf(percentageRate, flatRate))

        val activeRates = taxRateFetcher.findActiveTransactionRateForDate(calculationDate)

        assertEquals(setOf(percentageParentId, flatParentId), activeRates.keys)
        assertEquals(
            ActiveTaxRateDto(
                ratePercentage = BigDecimal("7.50"),
                rateFlatAmount = null,
                taxIsBilledToCustomerSeparately = false,
                taxIsIncludedInTaxableAmount = true
            ),
            activeRates.getValue(percentageParentId)
        )
        assertEquals(
            ActiveTaxRateDto(
                ratePercentage = null,
                rateFlatAmount = BigDecimal("2.0000"),
                taxIsBilledToCustomerSeparately = true,
                taxIsIncludedInTaxableAmount = true
            ),
            activeRates.getValue(flatParentId)
        )
    }

    @Test
    fun `no active rate on the date gives an empty map`() {
        `when`(taxRateRepository.findActiveWholeTransactionRatesByDate(calculationDate)).thenReturn(emptyList())

        assertTrue(taxRateFetcher.findActiveTransactionRateForDate(calculationDate).isEmpty())
    }

    @Test
    fun `active rates of line item tax types are keyed by their category row`() {
        val orgTaxTypeCategoryId = UUID.randomUUID()
        val lineItemRate = taxRateEntity(
            UUID.randomUUID(),
            ratePercentage = BigDecimal("16.00"),
            orgTaxTypeCategoryId = orgTaxTypeCategoryId
        )
        `when`(taxRateRepository.findActiveCategoryRatesByDate(calculationDate)).thenReturn(listOf(lineItemRate))

        val ratesByCategoryId = taxRateFetcher.findActiveRatesByOrgTaxTypeCategoryId(calculationDate)

        assertEquals(setOf(orgTaxTypeCategoryId), ratesByCategoryId.keys)
        assertEquals(BigDecimal("16.00"), ratesByCategoryId.getValue(orgTaxTypeCategoryId).ratePercentage)
    }

    @Test
    fun `a category is reported as missing its rate when none is in force on the date asked for`() {
        val coveredCategoryId = UUID.randomUUID()
        val laterRateCategoryId = UUID.randomUUID()
        val uncoveredCategoryId = UUID.randomUUID()
        val coveredToday = RateCoverageRequirement(coveredCategoryId, calculationDate)
        val coveredOnItsRateStart = RateCoverageRequirement(laterRateCategoryId, calculationDate.plusDays(30))
        val beforeItsRateStart = RateCoverageRequirement(laterRateCategoryId, calculationDate)
        val withoutAnyRate = RateCoverageRequirement(uncoveredCategoryId, calculationDate)
        `when`(taxRateRepository.findAllByOrgTaxTypeCategoryIdIn(anyNonNull<Collection<UUID>>())).thenReturn(
            listOf(
                taxRateEntity(UUID.randomUUID(), orgTaxTypeCategoryId = coveredCategoryId),
                taxRateEntity(
                    UUID.randomUUID(),
                    orgTaxTypeCategoryId = laterRateCategoryId,
                    startDate = calculationDate.plusDays(30)
                )
            )
        )

        val firstUncoveredDates = taxRateFetcher.findFirstUncoveredDates(
            listOf(coveredToday, coveredOnItsRateStart, beforeItsRateStart, withoutAnyRate)
        )

        assertEquals(
            mapOf(beforeItsRateStart to calculationDate, withoutAnyRate to calculationDate),
            firstUncoveredDates
        )
    }

    @Test
    fun `asking about no categories reads nothing`() {
        assertTrue(taxRateFetcher.findFirstUncoveredDates(emptyList()).isEmpty())
        verifyNoInteractions(taxRateRepository)
    }

    private fun taxRateEntity(
        orgJurisdictionTaxTypeId: UUID,
        ratePercentage: BigDecimal? = null,
        rateFlatAmount: BigDecimal? = null,
        billedSeparately: Boolean = false,
        orgTaxTypeCategoryId: UUID? = null,
        startDate: LocalDate = LocalDate.of(2026, 1, 1)
    ) = TaxRateEntity(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId = orgTaxTypeCategoryId,
        name = "Levy",
        ratePercentage = ratePercentage,
        rateFlatAmount = rateFlatAmount,
        taxIsBilledToCustomerSeparately = billedSeparately,
        taxIsIncludedInTaxableAmount = true,
        startDate = startDate
    )
}
