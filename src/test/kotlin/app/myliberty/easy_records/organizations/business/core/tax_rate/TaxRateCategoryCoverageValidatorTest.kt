package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceKind
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceSummary
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferences
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class TaxRateCategoryCoverageValidatorTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgTaxTypeCategoryId = UUID.randomUUID()
    private val newEndDate = LocalDate.of(2031, 12, 31)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val taxRateLookupFixture = TaxRateLookupFixture()
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val taxCategoryReferences = mock(TaxCategoryReferences::class.java)
    private val taxRateCategoryCoverageValidator = TaxRateCategoryCoverageValidator(
        orgJurisdictionTaxTypeFetcher,
        jurisdictionTaxTypeFetcher,
        taxRateLookupFixture.taxRateLookup,
        orgTaxTypeCategoryFetcher,
        taxCategoryReferences
    )

    @Test
    fun `a transaction level rate has no category to keep covered`() {
        val transactionRate = taxRate(orgTaxTypeCategoryId = null)

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(transactionRate, newEndDate)
        }
        verifyNoInteractions(taxRateLookupFixture.taxRateRepository, taxCategoryReferences)
    }

    @Test
    fun `another rate that runs past the new end date keeps the category covered`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        taxRateLookupFixture.holding(listOf(endedRate, taxRate(orgTaxTypeCategoryId, endDate = null)))
        stubBlockingDefault()

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `a rate that starts after the day following the new end date leaves a gap`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        val laterRate = taxRate(orgTaxTypeCategoryId, endDate = null, startDate = newEndDate.plusYears(2))
        taxRateLookupFixture.holding(listOf(endedRate, laterRate))
        stubReferences(listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1)))
        stubLabels()

        assertThrows(LibertyGenericException::class.java) {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `a rate that starts the day after the new end date leaves no gap`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        val followingRate = taxRate(orgTaxTypeCategoryId, endDate = null, startDate = newEndDate.plusDays(1))
        taxRateLookupFixture.holding(listOf(endedRate, followingRate))
        stubBlockingDefault()

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `a rate of another category does not keep the category covered`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        val otherCategoryRate = taxRate(UUID.randomUUID(), endDate = null)
        taxRateLookupFixture.holding(listOf(endedRate, otherCategoryRate))
        stubBlockingDefault()

        assertThrows(LibertyGenericException::class.java) {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `another rate that ends on the new end date leaves the next day uncovered`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        val endingRate = taxRate(orgTaxTypeCategoryId, endDate = newEndDate)
        taxRateLookupFixture.holding(listOf(endedRate, endingRate))
        stubBlockingDefault()

        assertThrows(LibertyGenericException::class.java) {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `another rate that ends the day after the new end date keeps the category covered`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        val coveringRate = taxRate(orgTaxTypeCategoryId, endDate = newEndDate.plusDays(1))
        taxRateLookupFixture.holding(listOf(endedRate, coveringRate))
        stubBlockingDefault()

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `an open ended rate does not keep its own category covered`() {
        val endedRate = taxRate(orgTaxTypeCategoryId, endDate = null)
        taxRateLookupFixture.holding(listOf(endedRate))
        stubBlockingDefault()

        assertThrows(LibertyGenericException::class.java) {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `a category with no references at all may lose its last rate`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        taxRateLookupFixture.holding(listOf(endedRate))
        val blockingKinds = setOf(TaxCategoryReferenceKind.DEFAULT, TaxCategoryReferenceKind.OVERRIDE)
        `when`(taxCategoryReferences.summarize(listOf(orgTaxTypeCategoryId), newEndDate.plusDays(1), blockingKinds))
            .thenReturn(emptyMap())

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `the last rate may end when nothing uses the category after it`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        taxRateLookupFixture.holding(listOf(endedRate))
        stubReferences(emptyList())

        assertDoesNotThrow {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }
    }

    @Test
    fun `the last rate cannot end while a default still uses the category`() {
        val endedRate = taxRate(orgTaxTypeCategoryId)
        taxRateLookupFixture.holding(listOf(endedRate))
        stubReferences(listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1)))
        stubLabels()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(endedRate, newEndDate)
        }

        assertEquals("This rate can't be ended on that date.", refusal.message)
        assertEquals(
            "You can't end this rate on 2031-12-31. " +
                "It is the only Standard rate for Kenya - VAT, and Standard is still used by: 1 default " +
                "Move those to another tax category first, then end this rate.",
            (refusal.payload as MessageParts).flattenToText()
        )
    }

    private fun stubBlockingDefault() {
        stubReferences(listOf(TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1)))
        stubLabels()
    }

    private fun stubReferences(summaries: List<TaxCategoryReferenceSummary>) {
        val blockingKinds = setOf(TaxCategoryReferenceKind.DEFAULT, TaxCategoryReferenceKind.OVERRIDE)
        `when`(taxCategoryReferences.summarize(listOf(orgTaxTypeCategoryId), newEndDate.plusDays(1), blockingKinds))
            .thenReturn(mapOf(orgTaxTypeCategoryId to summaries))
    }

    private fun stubLabels() {
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOf(orgTaxTypeCategoryId)))
            .thenReturn(mapOf(orgTaxTypeCategoryId to TaxCategory.STANDARD))
        val parent = OrgJurisdictionTaxTypeDto(
            id = orgJurisdictionTaxTypeId,
            createdById = UUID.randomUUID(),
            createdOn = OffsetDateTime.now(),
            referenceNumber = "OJTT000001",
            jurisdictionTaxTypeId = jurisdictionTaxTypeId,
            status = OrgJurisdictionTaxTypeStatus.ACTIVE,
            payableAccountCode = "2100",
        )
        `when`(orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)).thenReturn(parent)
        val platformTaxType = mock(PlatformTaxTypeDto::class.java)
        `when`(platformTaxType.label).thenReturn("Kenya - VAT")
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(mapOf(jurisdictionTaxTypeId to platformTaxType))
    }

    private fun taxRate(
        orgTaxTypeCategoryId: UUID?,
        endDate: LocalDate? = newEndDate.minusYears(1),
        startDate: LocalDate = newEndDate.minusYears(5)
    ) = TaxRateTestSupport.taxRateDto(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        name = "State",
        startDate = startDate,
        endDate = endDate,
        orgTaxTypeCategoryId = orgTaxTypeCategoryId,
        taxIsBilledToCustomerSeparately = false
    )
}
