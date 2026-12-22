package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.ObjectProvider
import java.time.LocalDate
import java.util.UUID
import java.util.stream.Stream

class TaxCategoryResolverTest {

    private val orgTaxTypeDefaultCategoryFetcher = mock(OrgTaxTypeDefaultCategoryFetcher::class.java)
    private val firstLookup = mock(ItemTaxCategoryLookup::class.java)
    private val secondLookup = mock(ItemTaxCategoryLookup::class.java)

    @Suppress("UNCHECKED_CAST")
    private val itemTaxCategoryLookups = mock(ObjectProvider::class.java) as ObjectProvider<ItemTaxCategoryLookup>

    private val taxCategoryResolver = TaxCategoryResolver(itemTaxCategoryLookups, orgTaxTypeDefaultCategoryFetcher)

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val date = LocalDate.of(2030, 6, 15)
    private val itemWithOwnCategory = UUID.randomUUID()
    private val itemWithoutCategory = UUID.randomUUID()

    @Test
    fun `an item with its own category keeps it and the others fall back to the default`() {
        stubLookups(firstLookup)
        `when`(firstLookup.findTaxCategories(listOf(itemWithOwnCategory, itemWithoutCategory), orgJurisdictionTaxTypeId, date))
            .thenReturn(mapOf(itemWithOwnCategory to TaxCategory.EXEMPT))
        `when`(orgTaxTypeDefaultCategoryFetcher.findDefaultCategoryForDate(orgJurisdictionTaxTypeId, date))
            .thenReturn(TaxCategory.STANDARD)

        val resolved = taxCategoryResolver.resolve(listOf(itemWithOwnCategory, itemWithoutCategory), orgJurisdictionTaxTypeId, date)

        assertEquals(mapOf(itemWithOwnCategory to TaxCategory.EXEMPT, itemWithoutCategory to TaxCategory.STANDARD), resolved)
    }

    @Test
    fun `an item answered by one lookup is not asked of the next`() {
        stubLookups(firstLookup, secondLookup)
        `when`(firstLookup.findTaxCategories(listOf(itemWithOwnCategory, itemWithoutCategory), orgJurisdictionTaxTypeId, date))
            .thenReturn(mapOf(itemWithOwnCategory to TaxCategory.REDUCED))
        `when`(secondLookup.findTaxCategories(listOf(itemWithoutCategory), orgJurisdictionTaxTypeId, date))
            .thenReturn(mapOf(itemWithoutCategory to TaxCategory.ZERO_RATED))

        val resolved = taxCategoryResolver.resolve(listOf(itemWithOwnCategory, itemWithoutCategory), orgJurisdictionTaxTypeId, date)

        assertEquals(mapOf(itemWithOwnCategory to TaxCategory.REDUCED, itemWithoutCategory to TaxCategory.ZERO_RATED), resolved)
    }

    @Test
    fun `later lookups are skipped once every item has a category`() {
        stubLookups(firstLookup, secondLookup)
        `when`(firstLookup.findTaxCategories(listOf(itemWithOwnCategory), orgJurisdictionTaxTypeId, date))
            .thenReturn(mapOf(itemWithOwnCategory to TaxCategory.REDUCED))

        taxCategoryResolver.resolve(listOf(itemWithOwnCategory), orgJurisdictionTaxTypeId, date)

        verify(secondLookup, never()).findTaxCategories(
            listOf(itemWithOwnCategory), orgJurisdictionTaxTypeId, date
        )
    }

    @Test
    fun `an item with no category and no default covering the date has no tax`() {
        stubLookups()

        val resolved = taxCategoryResolver.resolve(listOf(itemWithoutCategory), orgJurisdictionTaxTypeId, date)

        assertEquals(mapOf<UUID, TaxCategory?>(itemWithoutCategory to null), resolved)
    }

    @Test
    fun `the default is looked up once for a batch`() {
        stubLookups()

        taxCategoryResolver.resolve(listOf(itemWithOwnCategory, itemWithoutCategory), orgJurisdictionTaxTypeId, date)

        verify(orgTaxTypeDefaultCategoryFetcher).findDefaultCategoryForDate(orgJurisdictionTaxTypeId, date)
    }

    private fun stubLookups(vararg lookups: ItemTaxCategoryLookup) {
        `when`(itemTaxCategoryLookups.orderedStream()).thenReturn(Stream.of(*lookups))
    }
}
