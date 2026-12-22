package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.UUID

class OrgTaxTypeDefaultCategoryReferenceCounterTest {

    private val orgTaxTypeDefaultCategoryRepository = mock(OrgTaxTypeDefaultCategoryRepository::class.java)
    private val orgTaxTypeDefaultCategoryReferenceCounter =
        OrgTaxTypeDefaultCategoryReferenceCounter(orgTaxTypeDefaultCategoryRepository)

    @Test
    fun `the counter counts defaults and maps each category to its count`() {
        val orgTaxTypeCategoryId = UUID.randomUUID()
        val asOfDate = LocalDate.of(2030, 1, 1)
        val referenceCount = mock(OrgTaxTypeDefaultCategoryReferenceCount::class.java)
        `when`(referenceCount.orgTaxTypeCategoryId).thenReturn(orgTaxTypeCategoryId)
        `when`(referenceCount.referenceCount).thenReturn(2L)
        `when`(
            orgTaxTypeDefaultCategoryRepository.countCurrentOrFutureByCategory(listOf(orgTaxTypeCategoryId), asOfDate)
        ).thenReturn(listOf(referenceCount))

        val countsByCategoryId = orgTaxTypeDefaultCategoryReferenceCounter
            .countCurrentOrFutureReferences(listOf(orgTaxTypeCategoryId), asOfDate)

        assertEquals(mapOf(orgTaxTypeCategoryId to 2L), countsByCategoryId)
        assertEquals(TaxCategoryReferenceKind.DEFAULT, orgTaxTypeDefaultCategoryReferenceCounter.referenceKind)
    }
}
