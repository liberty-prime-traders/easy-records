package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDto
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeService
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class JurisdictionValidatorTest {

    private lateinit var validator: JurisdictionValidator

    private val province = jurisdictionDto("Province", code = "KE")
    private val region = jurisdictionDto("Region", parentJurisdictionId = province.id)

    @BeforeEach
    fun setUp() {
        val jurisdictionCache = mock(JurisdictionCache::class.java)
        val jurisdictionTypeService = mock(JurisdictionTypeService::class.java)
        `when`(jurisdictionCache.getAll()).thenReturn(listOf(province, region))
        `when`(jurisdictionTypeService.getAll()).thenReturn(emptyList())
        validator = JurisdictionValidator(jurisdictionCache, jurisdictionTypeService)
    }

    @Test
    fun `a jurisdiction name must have a value`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            validator.validateName(" ")
        }
        assertEquals("Name must not be blank", exception.message)
    }

    @Test
    fun `a jurisdiction type must exist`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            validator.validateTypeExists(UUID.randomUUID())
        }
        assertEquals("Jurisdiction type not found", exception.message)
    }

    @Test
    fun `a parent must exist`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            validator.validateParent(UUID.randomUUID(), province.id)
        }
        assertEquals("Parent jurisdiction not found", exception.message)
    }

    @Test
    fun `a jurisdiction cannot be its own parent`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            validator.validateParent(province.id, province.id)
        }
        assertEquals("A jurisdiction cannot be its own parent", exception.message)
    }

    @Test
    fun `a parent that descends from the jurisdiction is rejected with both names`() {
        val exception = assertThrows(LibertyGenericException::class.java) {
            validator.validateParent(region.id, province.id)
        }
        assertEquals(
            "Circular hierarchy detected: Region cannot be set as parent of Province because it is a descendant of Province",
            exception.message,
        )
    }

    @Test
    fun `an ancestor of the jurisdiction is an allowed parent`() {
        assertDoesNotThrow { validator.validateParent(province.id, region.id) }
    }

    @Test
    fun `a code needs the ISO 3166 shape`() {
        listOf("ke", "KEN", "KE-1234", "K").forEach { badCode ->
            val exception = assertThrows(LibertyGenericException::class.java) { validator.validateCode(badCode) }
            assertEquals("Code must be an ISO 3166 code such as KE or KE-110", exception.message)
        }
    }

    @Test
    fun `a country code and a subdivision code are accepted`() {
        assertDoesNotThrow { validator.validateCode("UG") }
        assertDoesNotThrow { validator.validateCode("KE-110") }
    }

    @Test
    fun `a code another jurisdiction holds is rejected`() {
        val exception = assertThrows(LibertyGenericException::class.java) { validator.validateCode("KE", region.id) }
        assertEquals("A jurisdiction with code 'KE' already exists", exception.message)
    }

    @Test
    fun `a jurisdiction can keep its own code`() {
        assertDoesNotThrow { validator.validateCode("KE", province.id, existingCode = "KE") }
    }

    @Test
    fun `a code cannot change or be cleared once set`() {
        val changed = assertThrows(LibertyGenericException::class.java) {
            validator.validateCode("UG", province.id, existingCode = "KE")
        }
        val cleared = assertThrows(LibertyGenericException::class.java) {
            validator.validateCode(null, province.id, existingCode = "KE")
        }
        assertEquals("The code of a jurisdiction cannot be changed once set", changed.message)
        assertEquals("The code of a jurisdiction cannot be changed once set", cleared.message)
    }

    private fun jurisdictionDto(name: String, parentJurisdictionId: UUID? = null, code: String? = null) = JurisdictionDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "REF-$name",
        name = name,
        jurisdictionTypeId = UUID.randomUUID(),
        parentJurisdictionId = parentJurisdictionId,
        code = code,
    )
}
