package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryRepository
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class OrgTaxTypeCategoryServiceTest {

    private val orgTaxTypeCategoryRepository = mock(OrgTaxTypeCategoryRepository::class.java)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val taxCategoryReferences = mock(TaxCategoryReferences::class.java)

    private val orgTaxTypeDefaultCategoryFetcher = mock(OrgTaxTypeDefaultCategoryFetcher::class.java)

    private val orgTaxTypeCategoryService = OrgTaxTypeCategoryService(
        orgTaxTypeCategoryRepository,
        orgJurisdictionTaxTypeFetcher,
        jurisdictionTaxTypeFetcher,
        taxCategoryReferences,
        orgTaxTypeDefaultCategoryFetcher
    )

    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    @Test
    fun `only the categories without an open row are created`() {
        stubOrgTaxType()
        stubExistingRows(categoryRow(TaxCategory.STANDARD), categoryRow(TaxCategory.EXEMPT))

        stubSupported(TaxCategory.entries.toSet())

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        assertEquals(
            setOf(TaxCategory.REDUCED, TaxCategory.ZERO_RATED),
            savedRows().map { it.taxCategory }.toSet()
        )
    }

    @Test
    fun `a category whose row has ended is created again`() {
        stubOrgTaxType()
        stubExistingRows(categoryRow(TaxCategory.STANDARD, endDate = today.minusDays(1)))

        stubSupported(setOf(TaxCategory.STANDARD))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        assertEquals(listOf(TaxCategory.STANDARD), savedRows().map { it.taxCategory })
    }

    @Test
    fun `new rows start today and belong to the organization tax type`() {
        stubOrgTaxType()
        stubExistingRows()

        stubSupported(setOf(TaxCategory.STANDARD))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        val savedRow = savedRows().single()
        assertEquals(orgJurisdictionTaxTypeId, savedRow.orgJurisdictionTaxTypeId)
        assertEquals(today, savedRow.startDate)
        assertEquals(null, savedRow.endDate)
    }

    @Test
    fun `an organization without registered tax types reads and saves nothing`() {
        `when`(orgJurisdictionTaxTypeFetcher.getAllDtos()).thenReturn(emptyList())

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        verify(orgTaxTypeCategoryRepository, never()).findOpenCategories(anyNonNull())
        verify(orgTaxTypeCategoryRepository, never()).saveAll(anyNonNull<Collection<OrgTaxTypeCategoryEntity>>())
    }

    @Test
    fun `every registered tax type is synced with one read of the open category rows`() {
        stubOrgTaxType()
        stubExistingRows()
        stubSupported(setOf(TaxCategory.STANDARD))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        verify(orgTaxTypeCategoryRepository, times(1)).findOpenCategories(anyNonNull())
    }

    @Test
    fun `a sync creates the supported categories of each registered jurisdiction tax type`() {
        stubOrgTaxType()
        stubExistingRows()
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId))
            .thenReturn(setOf(TaxCategory.STANDARD, TaxCategory.REDUCED))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        assertEquals(
            setOf(TaxCategory.STANDARD, TaxCategory.REDUCED),
            savedRows().map { it.taxCategory }.toSet()
        )
    }

    @Test
    fun `a sync closes the open rows of categories the definition no longer supports`() {
        stubOrgTaxType()
        val removedRow = categoryRow(TaxCategory.EXEMPT)
        val keptRow = categoryRow(TaxCategory.STANDARD)
        stubExistingRows(keptRow, removedRow)
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)).thenReturn(setOf(TaxCategory.STANDARD))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        assertEquals(today.minusDays(1), removedRow.endDate)
        assertEquals(null, keptRow.endDate)
    }

    @Test
    fun `a removed category that started today is closed on its start date`() {
        stubOrgTaxType()
        val removedRow = OrgTaxTypeCategoryEntity(orgJurisdictionTaxTypeId, TaxCategory.EXEMPT, today)
        stubExistingRows(removedRow)
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)).thenReturn(emptySet())

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        assertEquals(today, removedRow.endDate)
    }

    @Test
    fun `a sync is refused, closing nothing, when a category it would close is still a default`() {
        stubOrgTaxType()
        val removedRow = categoryRow(TaxCategory.EXEMPT)
        val keptRow = categoryRow(TaxCategory.STANDARD)
        stubExistingRows(keptRow, removedRow)
        stubSupported(setOf(TaxCategory.STANDARD))
        stubReferences(removedRow, TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeCategoryService.syncWithSupportedTaxCategories()
        }

        assertTrue(refusal.message.contains("${TaxCategory.EXEMPT.label} (1 default)"))
        assertNull(removedRow.endDate)
        verify(orgTaxTypeCategoryRepository, never()).saveAll(anyNonNull<Collection<OrgTaxTypeCategoryEntity>>())
    }

    @Test
    fun `a refused sync names the overrides with the product folder's noun`() {
        stubOrgTaxType()
        val removedRow = categoryRow(TaxCategory.EXEMPT)
        stubExistingRows(removedRow)
        stubSupported(emptySet())
        stubReferences(removedRow, TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 3, "product"))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeCategoryService.syncWithSupportedTaxCategories()
        }

        assertTrue(refusal.message.contains("(3 products)"))
    }

    @Test
    fun `a category that stays supported is never checked for references`() {
        stubOrgTaxType()
        stubExistingRows(categoryRow(TaxCategory.STANDARD))
        stubSupported(setOf(TaxCategory.STANDARD))

        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()

        verify(taxCategoryReferences).summarize(emptyList(), today, TaxCategoryReferenceKind.entries.toSet())
    }

    private fun stubOverrideSummary(row: OrgTaxTypeCategoryEntity, summary: TaxCategoryReferenceSummary) {
        `when`(taxCategoryReferences.summarize(listOf(row.id!!), today, setOf(TaxCategoryReferenceKind.OVERRIDE)))
            .thenReturn(mapOf(row.id!! to listOf(summary)))
    }

    private fun stubReferences(row: OrgTaxTypeCategoryEntity, summary: TaxCategoryReferenceSummary) {
        `when`(taxCategoryReferences.summarize(listOf(row.id!!), today, TaxCategoryReferenceKind.entries.toSet()))
            .thenReturn(mapOf(row.id!! to listOf(summary)))
    }

    @Test
    fun `the listing shows each category's usage with its pluralized item noun`() {
        val row = categoryRow(TaxCategory.STANDARD)
        row.id = UUID.randomUUID()
        `when`(orgTaxTypeCategoryRepository.findAll()).thenReturn(listOf(row))
        stubOverrideSummary(row, TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 3, "product"))

        val listedCategory = orgTaxTypeCategoryService.getAll().single()

        assertEquals(listOf(TaxCategoryUsage("products", 3)), listedCategory.usedBy)
    }

    @Test
    fun `a single user is named in the singular`() {
        val row = categoryRow(TaxCategory.STANDARD)
        row.id = UUID.randomUUID()
        `when`(orgTaxTypeCategoryRepository.findAll()).thenReturn(listOf(row))
        stubOverrideSummary(row, TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 1, "product"))

        assertEquals(listOf(TaxCategoryUsage("product", 1)), orgTaxTypeCategoryService.getAll().single().usedBy)
    }

    @Test
    fun `an override summary without an item noun is a programming error`() {
        val row = categoryRow(TaxCategory.STANDARD)
        row.id = UUID.randomUUID()
        `when`(orgTaxTypeCategoryRepository.findAll()).thenReturn(listOf(row))
        stubOverrideSummary(row, TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 2))

        assertThrows(IllegalArgumentException::class.java) { orgTaxTypeCategoryService.getAll() }
    }

    @Test
    fun `only an open category that is today's default is marked as the current default`() {
        val openRow = categoryRow(TaxCategory.STANDARD)
        openRow.id = UUID.randomUUID()
        val closedRow = categoryRow(TaxCategory.STANDARD, endDate = today.minusDays(1))
        closedRow.id = UUID.randomUUID()
        `when`(orgTaxTypeCategoryRepository.findAll()).thenReturn(listOf(openRow, closedRow))
        `when`(orgTaxTypeDefaultCategoryFetcher.findDefaultCategoriesForDate(listOf(orgJurisdictionTaxTypeId), today))
            .thenReturn(mapOf(orgJurisdictionTaxTypeId to TaxCategory.STANDARD))

        val listedCategories = orgTaxTypeCategoryService.getAll().associateBy { it.id }

        assertEquals(true, listedCategories.getValue(openRow.id!!).currentDefault)
        assertEquals(false, listedCategories.getValue(closedRow.id!!).currentDefault)
    }

    private fun stubOrgTaxType() {
        `when`(orgJurisdictionTaxTypeFetcher.getAllDtos()).thenReturn(
            listOf(
                OrgJurisdictionTaxTypeDto(
                    id = orgJurisdictionTaxTypeId,
                    createdById = UUID.randomUUID(),
                    createdOn = OffsetDateTime.now(),
                    referenceNumber = "OJT000001",
                    jurisdictionTaxTypeId = jurisdictionTaxTypeId,
                    payableAccountCode = "002.002.001"
                )
            )
        )
    }

    private fun stubSupported(taxCategories: Set<TaxCategory>) {
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)).thenReturn(taxCategories)
    }

    private fun stubExistingRows(vararg rows: OrgTaxTypeCategoryEntity) {
        rows.filter { it.id == null }.forEach { it.id = UUID.randomUUID() }
        `when`(orgTaxTypeCategoryRepository.findOpenCategories(listOf(orgJurisdictionTaxTypeId)))
            .thenReturn(rows.toList())
    }

    private fun categoryRow(taxCategory: TaxCategory, endDate: LocalDate? = null) =
        OrgTaxTypeCategoryEntity(orgJurisdictionTaxTypeId, taxCategory, today.minusDays(30), endDate)

    @Suppress("UNCHECKED_CAST")
    private fun savedRows(): List<OrgTaxTypeCategoryEntity> {
        val captor = ArgumentCaptor.forClass(Collection::class.java) as ArgumentCaptor<Collection<OrgTaxTypeCategoryEntity>>
        verify(orgTaxTypeCategoryRepository).saveAll(captor.capture())
        return captor.value.toList()
    }
}
