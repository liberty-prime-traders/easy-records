package app.myliberty.easy_records.platform.business.jurisdiction_type

import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinitions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class JurisdictionTypeSeederTest {

    private val jurisdictionTypeRepository = mock(JurisdictionTypeRepository::class.java)
    private val jurisdictionTypeSeeder = JurisdictionTypeSeeder(jurisdictionTypeRepository)

    @Test
    fun `every missing jurisdiction type is inserted with its code and name`() {
        `when`(jurisdictionTypeRepository.findAll()).thenReturn(emptyList())

        jurisdictionTypeSeeder.seed()

        @Suppress("UNCHECKED_CAST")
        val saved = ArgumentCaptor.forClass(List::class.java) as ArgumentCaptor<List<JurisdictionTypeEntity>>
        verify(jurisdictionTypeRepository).saveAll(saved.capture())
        assertEquals(JurisdictionTypeDefinitions.all.map { it.code }, saved.value.map { it.code })
        assertEquals(JurisdictionTypeDefinitions.all.map { it.name }, saved.value.map { it.name })
    }

    @Test
    fun `a jurisdiction type that matches its definition is not saved again`() {
        val matching = JurisdictionTypeEntity(
            name = JurisdictionTypeDefinitions.COUNTRY.name,
            description = JurisdictionTypeDefinitions.COUNTRY.description,
            code = JurisdictionTypeDefinitions.COUNTRY.code
        )
        `when`(jurisdictionTypeRepository.findAll()).thenReturn(listOf(matching))

        jurisdictionTypeSeeder.seed()

        verify(jurisdictionTypeRepository, never()).saveAll(anyList())
    }

    @Test
    fun `a hand edited name and description are restored from the definition`() {
        val edited = JurisdictionTypeEntity(
            name = "Nation",
            description = "Edited by hand",
            code = JurisdictionTypeDefinitions.COUNTRY.code
        )
        `when`(jurisdictionTypeRepository.findAll()).thenReturn(listOf(edited))

        jurisdictionTypeSeeder.seed()

        verify(jurisdictionTypeRepository).saveAll(listOf(edited))
        assertEquals(JurisdictionTypeDefinitions.COUNTRY.name, edited.name)
        assertEquals(JurisdictionTypeDefinitions.COUNTRY.description, edited.description)
    }
}
