package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.ItemTaxCategoryLookup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.ObjectProvider
import java.time.LocalDate
import java.util.UUID
import java.util.stream.Stream

@Suppress("UNCHECKED_CAST")
class TaxCategoryReferencesTest {

    private val taxCategoryReferenceCounter = mock(TaxCategoryReferenceCounter::class.java)
    private val itemTaxCategoryLookup = mock(ItemTaxCategoryLookup::class.java)
    private val taxCategoryReferenceCounters =
        mock(ObjectProvider::class.java) as ObjectProvider<TaxCategoryReferenceCounter>
    private val itemTaxCategoryLookups = mock(ObjectProvider::class.java) as ObjectProvider<ItemTaxCategoryLookup>
    private val taxCategoryReferences = TaxCategoryReferences(taxCategoryReferenceCounters, itemTaxCategoryLookups)

    private val categoryId = UUID.randomUUID()
    private val asOfDate = LocalDate.of(2030, 1, 1)

    init {
        `when`(taxCategoryReferenceCounters.orderedStream()).thenAnswer { Stream.of(taxCategoryReferenceCounter) }
        `when`(itemTaxCategoryLookups.orderedStream()).thenAnswer { Stream.of(itemTaxCategoryLookup) }
        `when`(taxCategoryReferenceCounter.referenceKind).thenReturn(TaxCategoryReferenceKind.DEFAULT)
        `when`(itemTaxCategoryLookup.itemNoun).thenReturn("product")
    }

    @Test
    fun `no categories means no summaries and no counting`() {
        val summaries = taxCategoryReferences.summarize(emptyList(), asOfDate)

        assertTrue(summaries.isEmpty())
        verify(taxCategoryReferenceCounter, never()).countCurrentOrFutureReferences(emptyList(), asOfDate)
    }

    @Test
    fun `a category's defaults and overrides are summarized separately with the item noun on overrides only`() {
        `when`(taxCategoryReferenceCounter.countCurrentOrFutureReferences(listOf(categoryId), asOfDate))
            .thenReturn(mapOf(categoryId to 1L))
        `when`(itemTaxCategoryLookup.countOverrides(listOf(categoryId), asOfDate)).thenReturn(mapOf(categoryId to 4L))

        val summaries = taxCategoryReferences.summarize(listOf(categoryId), asOfDate).getValue(categoryId)

        assertEquals(
            listOf(
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.DEFAULT, 1L, null),
                TaxCategoryReferenceSummary(TaxCategoryReferenceKind.OVERRIDE, 4L, "product")
            ),
            summaries
        )
    }

    @Test
    fun `a zero count is not a reference`() {
        `when`(taxCategoryReferenceCounter.countCurrentOrFutureReferences(listOf(categoryId), asOfDate))
            .thenReturn(mapOf(categoryId to 0L))
        `when`(itemTaxCategoryLookup.countOverrides(listOf(categoryId), asOfDate)).thenReturn(emptyMap())

        assertTrue(taxCategoryReferences.summarize(listOf(categoryId), asOfDate).isEmpty())
    }

    @Test
    fun `asking only for defaults never asks the item lookups`() {
        `when`(taxCategoryReferenceCounter.countCurrentOrFutureReferences(listOf(categoryId), asOfDate))
            .thenReturn(mapOf(categoryId to 2L))

        val summaries = taxCategoryReferences.summarize(
            listOf(categoryId),
            asOfDate,
            setOf(TaxCategoryReferenceKind.DEFAULT)
        )

        assertEquals(listOf(TaxCategoryReferenceKind.DEFAULT), summaries.getValue(categoryId).map { it.kind })
        verify(itemTaxCategoryLookup, never()).countOverrides(listOf(categoryId), asOfDate)
    }

    @Test
    fun `asking only for overrides never asks the counters`() {
        `when`(itemTaxCategoryLookup.countOverrides(listOf(categoryId), asOfDate)).thenReturn(mapOf(categoryId to 3L))

        val summaries = taxCategoryReferences.summarize(
            listOf(categoryId),
            asOfDate,
            setOf(TaxCategoryReferenceKind.OVERRIDE)
        )

        assertEquals(listOf(TaxCategoryReferenceKind.OVERRIDE), summaries.getValue(categoryId).map { it.kind })
        verify(taxCategoryReferenceCounter, never()).countCurrentOrFutureReferences(listOf(categoryId), asOfDate)
    }
}
