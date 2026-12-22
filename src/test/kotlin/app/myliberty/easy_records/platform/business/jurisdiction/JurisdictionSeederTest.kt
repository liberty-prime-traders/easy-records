package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinitions
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinitions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

class JurisdictionSeederTest {

    private val jurisdictionRepository = mock(JurisdictionRepository::class.java)
    private val jurisdictionTypeFetcher = mock(JurisdictionTypeFetcher::class.java)
    private val jurisdictionSeeder = JurisdictionSeeder(jurisdictionRepository, jurisdictionTypeFetcher)

    @Test
    fun `a missing jurisdiction is inserted under its type with its code`() {
        val countryTypeId = UUID.randomUUID()
        `when`(jurisdictionRepository.findAll()).thenReturn(emptyList())
        `when`(jurisdictionTypeFetcher.getIdsByCode()).thenReturn(mapOf(JurisdictionTypeDefinitions.COUNTRY.code to countryTypeId))
        `when`(jurisdictionRepository.save(any(JurisdictionEntity::class.java))).thenAnswer { it.getArgument<JurisdictionEntity>(0) }

        jurisdictionSeeder.seed()

        val saved = ArgumentCaptor.forClass(JurisdictionEntity::class.java)
        verify(jurisdictionRepository).save(saved.capture())
        assertEquals(JurisdictionDefinitions.KENYA.code, saved.value.code)
        assertEquals(JurisdictionDefinitions.KENYA.name, saved.value.name)
        assertEquals(countryTypeId, saved.value.jurisdictionTypeId)
    }

    @Test
    fun `an existing jurisdiction that matches its definition is not saved again`() {
        val matching = kenyaEntity(JurisdictionDefinitions.KENYA.name)
        `when`(jurisdictionRepository.findAll()).thenReturn(listOf(matching))
        `when`(jurisdictionTypeFetcher.getIdsByCode()).thenReturn(mapOf(JurisdictionTypeDefinitions.COUNTRY.code to UUID.randomUUID()))

        jurisdictionSeeder.seed()

        verify(jurisdictionRepository, never()).save(any(JurisdictionEntity::class.java))
        verify(jurisdictionRepository, never()).saveAll(anyList())
    }

    @Test
    fun `a hand edited jurisdiction name is restored from the definition`() {
        val renamed = kenyaEntity("Republic of Kenya")
        `when`(jurisdictionRepository.findAll()).thenReturn(listOf(renamed))
        `when`(jurisdictionTypeFetcher.getIdsByCode()).thenReturn(mapOf(JurisdictionTypeDefinitions.COUNTRY.code to UUID.randomUUID()))

        jurisdictionSeeder.seed()

        verify(jurisdictionRepository).saveAll(listOf(renamed))
        assertEquals(JurisdictionDefinitions.KENYA.name, renamed.name)
    }

    @Test
    fun `a jurisdiction whose type is not seeded stops the seeding`() {
        `when`(jurisdictionRepository.findAll()).thenReturn(emptyList())
        `when`(jurisdictionTypeFetcher.getIdsByCode()).thenReturn(emptyMap())

        val refusal = assertThrows(IllegalStateException::class.java) { jurisdictionSeeder.seed() }

        assertEquals("Jurisdiction type COUNTRY must be seeded before jurisdiction KE", refusal.message)
    }

    private fun kenyaEntity(name: String) = JurisdictionEntity(
        name = name,
        jurisdictionTypeId = UUID.randomUUID(),
        code = JurisdictionDefinitions.KENYA.code
    )
}
