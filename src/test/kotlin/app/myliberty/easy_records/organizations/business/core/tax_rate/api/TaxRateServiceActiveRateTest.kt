package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateEntity
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateRepository
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateValidator
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferences
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class TaxRateServiceActiveRateTest {

    private val taxRateRepository = mock(TaxRateRepository::class.java)
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val standardCategoryId = UUID.randomUUID()
    private val taxRateService = TaxRateService(
        taxRateMapper = mock(TaxRateMapper::class.java),
        taxRateCache = mock(TaxRateCache::class.java),
        taxRateValidator = mock(TaxRateValidator::class.java),
        orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java),
        jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java),
        taxRateRepository = taxRateRepository,
        orgTaxTypeCategoryFetcher = orgTaxTypeCategoryFetcher,
        taxCategoryReferences = mock(TaxCategoryReferences::class.java)
    )
    private val calculationDate = LocalDate.of(2026, 6, 15)

    init {
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryById()).thenReturn(mapOf(standardCategoryId to TaxCategory.STANDARD))
    }

    @Test
    fun `each active rate is keyed by its org jurisdiction tax type and keeps its billing flags`() {
        val percentageParentId = UUID.randomUUID()
        val flatParentId = UUID.randomUUID()
        val percentageRate = taxRateEntity(percentageParentId, ratePercentage = BigDecimal("7.50"))
        val flatRate = taxRateEntity(flatParentId, rateFlatAmount = BigDecimal("2.0000"))
        `when`(taxRateRepository.findActiveRateByDate(calculationDate)).thenReturn(listOf(percentageRate, flatRate))

        val activeRates = taxRateService.findActiveRateForDate(calculationDate)

        assertEquals(setOf(percentageParentId, flatParentId), activeRates.keys)
        assertEquals(
            ActiveTaxRateDto(
                ratePercentage = BigDecimal("7.50"),
                rateFlatAmount = null
            ),
            activeRates.getValue(percentageParentId).getValue(TaxCategory.STANDARD)
        )
        assertEquals(
            ActiveTaxRateDto(
                ratePercentage = null,
                rateFlatAmount = BigDecimal("2.0000")
            ),
            activeRates.getValue(flatParentId).getValue(TaxCategory.STANDARD)
        )
    }

    @Test
    fun `no active rate on the date gives an empty map`() {
        `when`(taxRateRepository.findActiveRateByDate(calculationDate)).thenReturn(emptyList())

        assertTrue(taxRateService.findActiveRateForDate(calculationDate).isEmpty())
    }

    @Test
    fun `a rate without a category is a transaction rate and never appears among line item rates`() {
        val transactionTaxTypeId = UUID.randomUUID()
        val lineItemTaxTypeId = UUID.randomUUID()
        val transactionRate =
            taxRateEntity(transactionTaxTypeId, ratePercentage = BigDecimal("3.00"), orgTaxTypeCategoryId = null)
        val lineItemRate = taxRateEntity(lineItemTaxTypeId, ratePercentage = BigDecimal("7.50"))
        val activeRates = listOf(transactionRate, lineItemRate)
        `when`(taxRateRepository.findActiveRateByDate(calculationDate)).thenReturn(activeRates)

        val transactionRates = taxRateService.findActiveTransactionRateForDate(calculationDate)

        assertEquals(setOf(lineItemTaxTypeId), taxRateService.findActiveRateForDate(calculationDate).keys)
        assertEquals(setOf(transactionTaxTypeId), transactionRates.keys)
        assertEquals(BigDecimal("3.00"), transactionRates.getValue(transactionTaxTypeId).ratePercentage)
        val ratesByCategoryId = taxRateService.findActiveRatesByOrgTaxTypeCategoryId(calculationDate)
        assertEquals(setOf(standardCategoryId), ratesByCategoryId.keys)
    }

    private fun taxRateEntity(
        orgJurisdictionTaxTypeId: UUID,
        ratePercentage: BigDecimal? = null,
        rateFlatAmount: BigDecimal? = null,
        orgTaxTypeCategoryId: UUID? = standardCategoryId
    ) = TaxRateEntity(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId = orgTaxTypeCategoryId,
        name = "Levy",
        ratePercentage = ratePercentage,
        rateFlatAmount = rateFlatAmount,
        startDate = LocalDate.of(2026, 1, 1)
    )
}
