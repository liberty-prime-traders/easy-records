package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.OrgJurisdictionTaxTypeCache
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class OrgJurisdictionTaxTypeFetcherTest {

    private val orgJurisdictionTaxTypeCache = mock(OrgJurisdictionTaxTypeCache::class.java)
    private val orgJurisdictionTaxTypeFetcher = OrgJurisdictionTaxTypeFetcher(orgJurisdictionTaxTypeCache)

    private val registered = orgTaxType()
    private val other = orgTaxType()

    @Test
    fun `a registered tax type is found and returned by id`() {
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(listOf(other, registered))

        assertEquals(registered, orgJurisdictionTaxTypeFetcher.findDto(registered.id))
        assertEquals(registered, orgJurisdictionTaxTypeFetcher.getDto(registered.id))
    }

    @Test
    fun `an unknown id finds nothing`() {
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(listOf(other))

        assertNull(orgJurisdictionTaxTypeFetcher.findDto(registered.id))
    }

    @Test
    fun `an unknown id is refused when it is required`() {
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(emptyList())

        val refusal = assertThrows(LibertyGenericException::class.java) { orgJurisdictionTaxTypeFetcher.getDto(registered.id) }

        assertEquals("Org jurisdiction tax type not found", refusal.message)
    }

    private fun orgTaxType() = OrgJurisdictionTaxTypeDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "OJTT000001",
        jurisdictionTaxTypeId = UUID.randomUUID(),
        payableAccountCode = "2100"
    )
}
