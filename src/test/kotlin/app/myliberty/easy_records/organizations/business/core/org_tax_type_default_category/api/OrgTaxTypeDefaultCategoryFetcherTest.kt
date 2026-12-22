package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryMapper
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.RateCoverageRequirement
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.DateTimes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.UUID

@WithDefaultOrganizationSession
class OrgTaxTypeDefaultCategoryFetcherTest {

    private val orgTaxTypeDefaultCategoryRepository = mock(OrgTaxTypeDefaultCategoryRepository::class.java)
    private val orgTaxTypeDefaultCategoryMapper = mock(OrgTaxTypeDefaultCategoryMapper::class.java)
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val taxRateFetcher = mock(TaxRateFetcher::class.java)

    private val orgTaxTypeDefaultCategoryFetcher = OrgTaxTypeDefaultCategoryFetcher(
        orgTaxTypeDefaultCategoryRepository,
        orgTaxTypeDefaultCategoryMapper,
        orgTaxTypeCategoryFetcher,
        orgJurisdictionTaxTypeFetcher,
        taxRateFetcher
    )

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()
    private val zeroRatedCategoryId = UUID.randomUUID()
    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    init {
        stubOrgTaxTypeStatus(OrgJurisdictionTaxTypeStatus.ACTIVE)
    }

    @Test
    fun `no default is found for a date no row covers`() {
        assertNull(orgTaxTypeDefaultCategoryFetcher.findDefaultCategoryForDate(orgJurisdictionTaxTypeId, today))
    }

    @Test
    fun `several tax types are resolved with one read of the rows and one of the categories`() {
        val otherOrgTaxTypeId = UUID.randomUUID()
        val ids = listOf(orgJurisdictionTaxTypeId, otherOrgTaxTypeId)
        `when`(orgTaxTypeDefaultCategoryRepository.findAllCoveringDate(ids, today)).thenReturn(
            listOf(
                defaultRow(reducedCategoryId, today.minusDays(5)),
                OrgTaxTypeDefaultCategoryEntity(otherOrgTaxTypeId, standardCategoryId, today.minusDays(9))
            )
        )
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOf(reducedCategoryId, standardCategoryId)))
            .thenReturn(mapOf(reducedCategoryId to TaxCategory.REDUCED, standardCategoryId to TaxCategory.STANDARD))

        assertEquals(
            mapOf(orgJurisdictionTaxTypeId to TaxCategory.REDUCED, otherOrgTaxTypeId to TaxCategory.STANDARD),
            orgTaxTypeDefaultCategoryFetcher.findDefaultCategoriesForDate(ids, today)
        )
        verify(orgTaxTypeDefaultCategoryRepository, times(1)).findAllCoveringDate(ids, today)
        verify(orgTaxTypeCategoryFetcher, times(1)).getTaxCategoryByIds(anyNonNull())
    }

    @Test
    fun `no tax types means no reads`() {
        assertEquals(emptyMap<UUID, TaxCategory>(), orgTaxTypeDefaultCategoryFetcher.findDefaultCategoriesForDate(emptyList(), today))
        verify(orgTaxTypeDefaultCategoryRepository, never()).findAllCoveringDate(anyNonNull(), anyNonNull())
    }

    @Test
    fun `the default covering a date is returned as its category`() {
        `when`(orgTaxTypeDefaultCategoryRepository.findAllCoveringDate(listOf(orgJurisdictionTaxTypeId), today))
            .thenReturn(listOf(defaultRow(reducedCategoryId, today.minusDays(5))))
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOf(reducedCategoryId))).thenReturn(mapOf(reducedCategoryId to TaxCategory.REDUCED))

        assertEquals(TaxCategory.REDUCED, orgTaxTypeDefaultCategoryFetcher.findDefaultCategoryForDate(orgJurisdictionTaxTypeId, today))
    }

    private fun defaultRow(orgTaxTypeCategoryId: UUID, startDate: LocalDate, endDate: LocalDate? = null) =
        OrgTaxTypeDefaultCategoryEntity(orgJurisdictionTaxTypeId, orgTaxTypeCategoryId, startDate, endDate)

    @Test
    fun `all defaults of the organization are listed newest first`() {
        val olderRow = defaultRow(standardCategoryId, today.minusDays(60), today.minusDays(31))
        val newerRow = defaultRow(reducedCategoryId, today.minusDays(30))
        stubCategories()
        `when`(orgTaxTypeDefaultCategoryRepository.findAll()).thenReturn(listOf(olderRow, newerRow))
        val olderResponse = responseDto(TaxCategory.STANDARD, DefaultCategoryStatus.ENDED, olderRow)
        val newerResponse = responseDto(TaxCategory.REDUCED, DefaultCategoryStatus.CURRENT, newerRow)
        stubMapping(olderRow, TaxCategory.STANDARD, olderResponse)
        stubMapping(newerRow, TaxCategory.REDUCED, newerResponse)

        assertEquals(listOf(newerResponse, olderResponse), orgTaxTypeDefaultCategoryFetcher.getAll())
    }

    @Test
    fun `a current default whose category has no rate today is flagged`() {
        val defaultWithoutRate = defaultRow(standardCategoryId, today.minusDays(30))
        stubCategories()
        stubMissingRequirements(RateCoverageRequirement(standardCategoryId, today))
        val flaggedResponse = responseDto(TaxCategory.STANDARD, DefaultCategoryStatus.CURRENT, defaultWithoutRate)
        stubMapping(defaultWithoutRate, TaxCategory.STANDARD, flaggedResponse, rateIsMissing = true)

        assertEquals(
            listOf(flaggedResponse),
            orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(defaultWithoutRate))
        )
    }

    @Test
    fun `a default of an inactive tax type is never checked for a rate`() {
        stubOrgTaxTypeStatus(OrgJurisdictionTaxTypeStatus.INACTIVE)
        val defaultWithoutRate = defaultRow(standardCategoryId, today.minusDays(30))
        stubCategories()
        val unflaggedResponse = responseDto(TaxCategory.STANDARD, DefaultCategoryStatus.CURRENT, defaultWithoutRate)
        stubMapping(defaultWithoutRate, TaxCategory.STANDARD, unflaggedResponse)

        assertEquals(
            listOf(unflaggedResponse),
            orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(defaultWithoutRate))
        )
        verify(taxRateFetcher).findFirstUncoveredDates(emptyList())
    }

    @Test
    fun `a scheduled default is checked for rates from its own start date on`() {
        val scheduledStart = today.plusDays(20)
        val scheduledDefault = defaultRow(reducedCategoryId, scheduledStart)
        stubCategories()
        val scheduledResponse = responseDto(TaxCategory.REDUCED, DefaultCategoryStatus.FUTURE, scheduledDefault)
        stubMapping(scheduledDefault, TaxCategory.REDUCED, scheduledResponse)

        orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(scheduledDefault))

        verify(taxRateFetcher)
            .findFirstUncoveredDates(listOf(RateCoverageRequirement(reducedCategoryId, scheduledStart)))
    }

    @Test
    fun `an ended default and a category that carries no rate are never checked for a rate`() {
        val endedDefault = defaultRow(standardCategoryId, today.minusDays(60), today.minusDays(31))
        val zeroRatedDefault = defaultRow(zeroRatedCategoryId, today.minusDays(30))
        stubCategories()
        stubMapping(
            endedDefault,
            TaxCategory.STANDARD,
            responseDto(TaxCategory.STANDARD, DefaultCategoryStatus.ENDED, endedDefault)
        )
        stubMapping(
            zeroRatedDefault,
            TaxCategory.ZERO_RATED,
            responseDto(TaxCategory.ZERO_RATED, DefaultCategoryStatus.CURRENT, zeroRatedDefault)
        )

        orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(endedDefault, zeroRatedDefault))

        verify(taxRateFetcher).findFirstUncoveredDates(emptyList())
    }

    @Test
    fun `touched rows are mapped newest first with their categories read once`() {
        val closedRow = defaultRow(standardCategoryId, today.minusDays(60), today.plusDays(4))
        val newRow = defaultRow(reducedCategoryId, today.plusDays(5))
        stubCategories()
        val closedResponse = responseDto(TaxCategory.STANDARD, DefaultCategoryStatus.CURRENT, closedRow)
        val newResponse = responseDto(TaxCategory.REDUCED, DefaultCategoryStatus.FUTURE, newRow)
        stubMapping(closedRow, TaxCategory.STANDARD, closedResponse)
        stubMapping(newRow, TaxCategory.REDUCED, newResponse)

        assertEquals(listOf(newResponse, closedResponse), orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(closedRow, newRow)))
        verify(orgTaxTypeCategoryFetcher, times(1)).getTaxCategoryByIds(anyNonNull())
    }

    private fun stubOrgTaxTypeStatus(status: OrgJurisdictionTaxTypeStatus) {
        val orgJurisdictionTaxType = OrgJurisdictionTaxTypeDto(
            id = orgJurisdictionTaxTypeId,
            createdById = UUID.randomUUID(),
            createdOn = DateTimes.Offset.Now.organization(),
            referenceNumber = "OJT000001",
            jurisdictionTaxTypeId = UUID.randomUUID(),
            status = status,
            payableAccountCode = "002.002.001"
        )
        `when`(orgJurisdictionTaxTypeFetcher.getAllDtos()).thenReturn(listOf(orgJurisdictionTaxType))
    }

    private fun stubCategories() {
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(anyNonNull())).thenReturn(
            mapOf(
                standardCategoryId to TaxCategory.STANDARD,
                reducedCategoryId to TaxCategory.REDUCED,
                zeroRatedCategoryId to TaxCategory.ZERO_RATED
            )
        )
    }

    private fun stubMissingRequirements(vararg missingRequirements: RateCoverageRequirement) {
        `when`(taxRateFetcher.findFirstUncoveredDates(anyNonNull()))
            .thenReturn(missingRequirements.associateWith { it.coveredFromDate })
    }

    private fun stubMapping(
        row: OrgTaxTypeDefaultCategoryEntity,
        taxCategory: TaxCategory,
        response: OrgTaxTypeDefaultCategoryResponseDto,
        rateIsMissing: Boolean = false
    ) {
        `when`(orgTaxTypeDefaultCategoryMapper.toResponseDto(row, taxCategory, today, rateIsMissing))
            .thenReturn(response)
    }

    private fun responseDto(taxCategory: TaxCategory, status: DefaultCategoryStatus, row: OrgTaxTypeDefaultCategoryEntity) =
        OrgTaxTypeDefaultCategoryResponseDto(
            id = UUID.randomUUID(),
            orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
            taxCategory = taxCategory,
            taxCategoryLabel = taxCategory.label,
            status = status,
            startDate = row.startDate,
            endDate = row.endDate,
            rateIsMissing = false
        )
}
