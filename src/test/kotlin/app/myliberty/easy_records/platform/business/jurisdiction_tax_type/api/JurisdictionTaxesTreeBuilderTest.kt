package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.JurisdictionTaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class JurisdictionTaxesTreeBuilderTest {

    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val taxTypeFetcher = mock(TaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeCache = mock(JurisdictionTaxTypeCache::class.java)
    private val jurisdictionFetcher = mock(JurisdictionFetcher::class.java)
    private val jurisdictionTaxesTreeBuilder = JurisdictionTaxesTreeBuilder(
        orgJurisdictionTaxTypeFetcher,
        taxTypeFetcher,
        jurisdictionTaxTypeCache,
        jurisdictionFetcher
    )

    private val country = jurisdictionDto(name = "Kenya")
    private val county = jurisdictionDto(name = "Nairobi", parentJurisdictionId = country.id)
    private val emptyCounty = jurisdictionDto(name = "Mombasa", parentJurisdictionId = country.id)
    private val lineItemTaxType = taxTypeDto(name = "Levy")
    private val transactionTaxType = taxTypeDto(name = "Stamp", taxApplicationLevel = TaxApplicationLevel.TRANSACTION)

    @Test
    fun `tax types hang under their jurisdiction and carry the categories they support`() {
        val countryLink = jurisdictionTaxTypeDto(taxTypeId = lineItemTaxType.id, jurisdictionId = country.id)
        stub(listOf(countryLink), assignedIds = emptySet())

        val roots = jurisdictionTaxesTreeBuilder.getAvailableTaxTypes()

        val countryNode = roots.single()
        assertEquals("Kenya", countryNode.label)
        assertFalse(countryNode.selectable)
        val taxTypeNode = countryNode.children.single()
        assertEquals(countryLink.id, taxTypeNode.key)
        assertEquals("Kenya - Levy", taxTypeNode.label)
        assertTrue(taxTypeNode.selectable)
        assertEquals(TaxCategory.entries.toSet(), taxTypeNode.data?.supportedTaxCategories)
    }

    @Test
    fun `a transaction level tax type carries no categories`() {
        val link = jurisdictionTaxTypeDto(taxTypeId = transactionTaxType.id, jurisdictionId = country.id)
        stub(listOf(link), assignedIds = emptySet())

        val taxTypeNode = jurisdictionTaxesTreeBuilder.getAvailableTaxTypes().single().children.single()

        assertTrue(taxTypeNode.data?.supportedTaxCategories.orEmpty().isEmpty())
    }

    @Test
    fun `an already registered link is not offered and its empty jurisdiction is dropped`() {
        val link = jurisdictionTaxTypeDto(taxTypeId = lineItemTaxType.id, jurisdictionId = country.id)
        stub(listOf(link), assignedIds = setOf(link.id))

        assertTrue(jurisdictionTaxesTreeBuilder.getAvailableTaxTypes().isEmpty())
    }

    @Test
    fun `a child jurisdiction nests under its parent and one without tax types is dropped`() {
        val countyLink = jurisdictionTaxTypeDto(taxTypeId = lineItemTaxType.id, jurisdictionId = county.id)
        stub(listOf(countyLink), assignedIds = emptySet())

        val countryNode = jurisdictionTaxesTreeBuilder.getAvailableTaxTypes().single()

        assertEquals(listOf("Nairobi"), countryNode.children.map { it.label })
        assertEquals(listOf(countyLink.id), countryNode.children.single().children.map { it.key })
    }

    @Test
    fun `a link whose tax type is gone is listed without data`() {
        val link = jurisdictionTaxTypeDto(taxTypeId = UUID.randomUUID(), jurisdictionId = country.id)
        stub(listOf(link), assignedIds = emptySet())

        val taxTypeNode = jurisdictionTaxesTreeBuilder.getAvailableTaxTypes().single().children.single()

        assertEquals(null, taxTypeNode.data)
    }

    private fun stub(activeLinks: List<JurisdictionTaxTypeDto>, assignedIds: Set<UUID>) {
        `when`(orgJurisdictionTaxTypeFetcher.getAlreadyAssignedIds()).thenReturn(assignedIds)
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(listOf(lineItemTaxType, transactionTaxType))
        `when`(jurisdictionTaxTypeCache.getActive()).thenReturn(activeLinks)
        `when`(jurisdictionFetcher.getAllDtos()).thenReturn(listOf(country, county, emptyCounty))
    }
}
