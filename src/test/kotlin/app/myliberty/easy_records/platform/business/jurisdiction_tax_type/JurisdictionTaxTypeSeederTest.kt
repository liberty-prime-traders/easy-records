package app.myliberty.easy_records.platform.business.jurisdiction_tax_type

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinitions
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxCode
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeCode
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

class JurisdictionTaxTypeSeederTest {

    private val jurisdictionTaxTypeRepository = mock(JurisdictionTaxTypeRepository::class.java)
    private val jurisdictionFetcher = mock(JurisdictionFetcher::class.java)
    private val taxTypeFetcher = mock(TaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeSeeder =
        JurisdictionTaxTypeSeeder(jurisdictionTaxTypeRepository, jurisdictionFetcher, taxTypeFetcher)

    private val kenyaId = UUID.randomUUID()
    private val vatId = UUID.randomUUID()
    private val turnoverTaxId = UUID.randomUUID()

    private fun seededParents() {
        `when`(jurisdictionFetcher.getIdsByCode()).thenReturn(mapOf(JurisdictionDefinitions.KENYA.code to kenyaId))
        `when`(taxTypeFetcher.getIdsByCode()).thenReturn(mapOf(TaxTypeCode.VAT to vatId, TaxTypeCode.TOT to turnoverTaxId))
    }

    @Test
    fun `every missing link is inserted with its code`() {
        seededParents()
        `when`(jurisdictionTaxTypeRepository.findAll()).thenReturn(emptyList())

        jurisdictionTaxTypeSeeder.seed()

        @Suppress("UNCHECKED_CAST")
        val saved = ArgumentCaptor.forClass(List::class.java) as ArgumentCaptor<List<JurisdictionTaxTypeEntity>>
        verify(jurisdictionTaxTypeRepository).saveAll(saved.capture())
        assertEquals(setOf(JurisdictionTaxCode.KE_VAT, JurisdictionTaxCode.KE_TOT), saved.value.map { it.code }.toSet())
        val kenyaVat = saved.value.single { it.code == JurisdictionTaxCode.KE_VAT }
        assertEquals(kenyaId, kenyaVat.jurisdictionId)
        assertEquals(vatId, kenyaVat.taxTypeId)
    }

    @Test
    fun `a link that already has its code is left alone even when it was deactivated`() {
        seededParents()
        val stopped = JurisdictionTaxTypeEntity(vatId, kenyaId, JurisdictionTaxCode.KE_VAT, active = false)
        val turnoverTax = JurisdictionTaxTypeEntity(turnoverTaxId, kenyaId, JurisdictionTaxCode.KE_TOT)
        `when`(jurisdictionTaxTypeRepository.findAll()).thenReturn(listOf(stopped, turnoverTax))

        jurisdictionTaxTypeSeeder.seed()

        verify(jurisdictionTaxTypeRepository, never()).saveAll(anyList())
    }

    @Test
    fun `a jurisdiction that is not seeded stops the seeding`() {
        `when`(jurisdictionFetcher.getIdsByCode()).thenReturn(emptyMap())
        `when`(taxTypeFetcher.getIdsByCode()).thenReturn(mapOf(TaxTypeCode.VAT to vatId, TaxTypeCode.TOT to turnoverTaxId))
        `when`(jurisdictionTaxTypeRepository.findAll()).thenReturn(emptyList())

        val refusal = assertThrows(IllegalStateException::class.java) { jurisdictionTaxTypeSeeder.seed() }

        assertEquals("Jurisdiction KE must be seeded before KE_VAT", refusal.message)
    }
}
