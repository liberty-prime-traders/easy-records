package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeCode
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDefinition
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDefinitions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class TaxTypeSeederTest {

    private val taxTypeRepository = mock(TaxTypeRepository::class.java)
    private val taxTypeSeeder = TaxTypeSeeder(taxTypeRepository)

    @Test
    fun `every tax type code without a row is inserted with its definition`() {
        `when`(taxTypeRepository.findAll()).thenReturn(emptyList())

        taxTypeSeeder.seed()

        @Suppress("UNCHECKED_CAST")
        val saved = ArgumentCaptor.forClass(List::class.java) as ArgumentCaptor<List<TaxTypeEntity>>
        verify(taxTypeRepository).saveAll(saved.capture())
        assertEquals(TaxTypeDefinitions.all.map { it.code }.toSet(), saved.value.mapNotNull { it.code }.toSet())
        val turnoverTax = saved.value.single { it.code == TaxTypeCode.TOT }
        assertEquals(TaxTypeDefinitions.TOT.name, turnoverTax.name)
        assertEquals(TaxTypeDefinitions.TOT.taxApplicationLevel, turnoverTax.taxApplicationLevel)
    }

    @Test
    fun `a tax type that matches its definition is not saved again`() {
        `when`(taxTypeRepository.findAll()).thenReturn(
            listOf(taxTypeEntity(TaxTypeDefinitions.VAT), taxTypeEntity(TaxTypeDefinitions.TOT))
        )

        taxTypeSeeder.seed()

        verify(taxTypeRepository, never()).saveAll(anyList())
    }

    @Test
    fun `columns other than name and description are never rewritten`() {
        val editedVat = taxTypeEntity(TaxTypeDefinitions.VAT).also { it.taxTriggers = setOf(TaxTrigger.SALE) }
        `when`(taxTypeRepository.findAll()).thenReturn(listOf(editedVat, taxTypeEntity(TaxTypeDefinitions.TOT)))

        taxTypeSeeder.seed()

        verify(taxTypeRepository, never()).saveAll(anyList())
        assertEquals(setOf(TaxTrigger.SALE), editedVat.taxTriggers)
    }

    @Test
    fun `a hand edited name and description are restored from the definition`() {
        val editedVat = taxTypeEntity(TaxTypeDefinitions.VAT).also {
            it.name = "Value Added Tax"
            it.description = "Edited by hand"
        }
        val turnoverTax = taxTypeEntity(TaxTypeDefinitions.TOT)
        `when`(taxTypeRepository.findAll()).thenReturn(listOf(editedVat, turnoverTax))

        taxTypeSeeder.seed()

        @Suppress("UNCHECKED_CAST")
        val saved = ArgumentCaptor.forClass(List::class.java) as ArgumentCaptor<List<TaxTypeEntity>>
        verify(taxTypeRepository).saveAll(saved.capture())
        assertEquals(listOf(editedVat), saved.value)
        assertEquals(TaxTypeDefinitions.VAT.name, editedVat.name)
        assertEquals(TaxTypeDefinitions.VAT.description, editedVat.description)
    }

    private fun taxTypeEntity(definition: TaxTypeDefinition) = TaxTypeEntity(
        name = definition.name,
        description = definition.description,
        calculationMethod = definition.calculationMethod,
        taxRecoveryType = definition.taxRecoveryType,
        taxApplicationLevel = definition.taxApplicationLevel,
        taxTriggers = definition.taxTriggers,
        code = definition.code
    )
}
