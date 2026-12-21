package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.JurisdictionTaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class JurisdictionTaxTypeFetcherTest {

    private val jurisdictionTaxTypeCache = mock(JurisdictionTaxTypeCache::class.java)
    private val jurisdictionFetcher = mock(JurisdictionFetcher::class.java)
    private val taxTypeFetcher = mock(TaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher =
        JurisdictionTaxTypeFetcher(jurisdictionTaxTypeCache, jurisdictionFetcher, taxTypeFetcher)

    private val jurisdiction = jurisdictionDto(name = "Kenya")
    private val lineItemTaxType = taxTypeDto(name = "Levy")
    private val transactionTaxType = taxTypeDto(name = "Stamp", taxApplicationLevel = TaxApplicationLevel.TRANSACTION)
    private val lineItemLink = jurisdictionTaxTypeDto(taxTypeId = lineItemTaxType.id, jurisdictionId = jurisdiction.id)
    private val transactionLink = jurisdictionTaxTypeDto(taxTypeId = transactionTaxType.id, jurisdictionId = jurisdiction.id)

    @Test
    fun `a line item tax type without a definition supports every category`() {
        stubLinks(lineItemLink)

        val supportedTaxCategories = jurisdictionTaxTypeFetcher.getSupportedTaxCategories(lineItemLink.id)

        assertEquals(TaxCategory.entries.toSet(), supportedTaxCategories)
    }

    @Test
    fun `a transaction level tax type supports no category`() {
        stubLinks(transactionLink)

        assertTrue(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(transactionLink.id).isEmpty())
    }

    @Test
    fun `the calculation method comes from the linked tax type`() {
        stubLinks(lineItemLink)

        assertEquals(lineItemTaxType.calculationMethod, jurisdictionTaxTypeFetcher.getCalculationMethod(lineItemLink.id))
    }

    @Test
    fun `the application level comes from the linked tax type`() {
        stubLinks(transactionLink)

        assertEquals(TaxApplicationLevel.TRANSACTION, jurisdictionTaxTypeFetcher.getTaxApplicationLevel(transactionLink.id))
    }

    @Test
    fun `an unknown link id is refused`() {
        stubLinks(lineItemLink)

        assertThrows(LibertyGenericException::class.java) { jurisdictionTaxTypeFetcher.getTaxType(UUID.randomUUID()) }
    }

    @Test
    fun `a link whose tax type is gone is refused`() {
        `when`(jurisdictionTaxTypeCache.getAll()).thenReturn(listOf(lineItemLink))
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(emptyList())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            jurisdictionTaxTypeFetcher.getTaxType(lineItemLink.id)
        }

        assertEquals("Tax type not found for jurisdiction link", refusal.message)
    }

    @Test
    fun `names are looked up only for the requested links`() {
        stubLinks(lineItemLink, transactionLink)

        val names = jurisdictionTaxTypeFetcher.getNames(listOf(lineItemLink.id))

        assertEquals(mapOf(lineItemLink.id to JurisdictionTaxTypeNames("Kenya", "Levy")), names)
    }

    @Test
    fun `no requested ids means no names and no reads`() {
        assertTrue(jurisdictionTaxTypeFetcher.getNames(emptyList()).isEmpty())
    }

    @Test
    fun `a requested link whose jurisdiction is gone is refused`() {
        `when`(jurisdictionTaxTypeCache.getAll()).thenReturn(listOf(lineItemLink))
        `when`(jurisdictionFetcher.getAllDtos()).thenReturn(emptyList())
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(listOf(lineItemTaxType))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            jurisdictionTaxTypeFetcher.getNames(listOf(lineItemLink.id))
        }

        assertEquals("Jurisdiction not found for jurisdiction link", refusal.message)
    }

    @Test
    fun `a requested link whose tax type is gone is refused`() {
        `when`(jurisdictionTaxTypeCache.getAll()).thenReturn(listOf(lineItemLink))
        `when`(jurisdictionFetcher.getAllDtos()).thenReturn(listOf(jurisdiction))
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(emptyList())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            jurisdictionTaxTypeFetcher.getNames(listOf(lineItemLink.id))
        }

        assertEquals("Tax type not found for jurisdiction link", refusal.message)
    }

    @Test
    fun `the index labels each link with its jurisdiction and tax type and skips orphaned links`() {
        val orphanedLink = jurisdictionTaxTypeDto(taxTypeId = UUID.randomUUID(), jurisdictionId = jurisdiction.id)
        stubLinks(lineItemLink, orphanedLink)

        val index = jurisdictionTaxTypeFetcher.buildIndex()

        assertEquals(setOf(lineItemLink.id), index.keys)
        val indexedTaxType = index.getValue(lineItemLink.id)
        assertEquals("Kenya - Levy", indexedTaxType.label)
        assertEquals(TaxCategory.entries.toSet(), indexedTaxType.supportedTaxCategories)
    }

    @Test
    fun `an index link whose jurisdiction is gone is skipped`() {
        `when`(jurisdictionTaxTypeCache.getAll()).thenReturn(listOf(lineItemLink))
        `when`(jurisdictionFetcher.getAllDtos()).thenReturn(emptyList())
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(listOf(lineItemTaxType))

        assertTrue(jurisdictionTaxTypeFetcher.buildIndex().isEmpty())
    }

    @Test
    fun `active ids come from the active links`() {
        `when`(jurisdictionTaxTypeCache.getActive()).thenReturn(listOf(lineItemLink))

        assertEquals(setOf(lineItemLink.id), jurisdictionTaxTypeFetcher.getActiveIds())
    }

    private fun stubLinks(vararg links: JurisdictionTaxTypeDto) {
        `when`(jurisdictionTaxTypeCache.getAll()).thenReturn(links.toList())
        `when`(jurisdictionFetcher.getAllDtos()).thenReturn(listOf(jurisdiction))
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(listOf(lineItemTaxType, transactionTaxType))
    }
}
