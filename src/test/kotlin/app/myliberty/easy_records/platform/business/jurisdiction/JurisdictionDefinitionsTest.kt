package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinition
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinitions
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinitions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class JurisdictionDefinitionsTest {

    private fun definition(code: String, parentCode: String? = null) =
        JurisdictionDefinition(code, code, JurisdictionTypeDefinitions.COUNTRY, parentCode)

    @Test
    fun `a child listed before its parent is ordered after it`() {
        val ordered = JurisdictionDefinitions.parentsFirst(
            listOf(definition("KE-110", "KE"), definition("KE"))
        )

        assertEquals(listOf("KE", "KE-110"), ordered.map { it.code })
    }

    @Test
    fun `a parent that is not defined is refused`() {
        val refusal = assertThrows(IllegalStateException::class.java) {
            JurisdictionDefinitions.parentsFirst(listOf(definition("KE-110", "KE")))
        }

        assertEquals("Parent KE of KE-110 is not defined", refusal.message)
    }

    @Test
    fun `parents that form a loop are refused`() {
        val refusal = assertThrows(IllegalStateException::class.java) {
            JurisdictionDefinitions.parentsFirst(listOf(definition("A", "B"), definition("B", "A")))
        }

        assertEquals("Jurisdictions A, B are each other's ancestors", refusal.message)
    }

    @Test
    fun `the jurisdictions defined in code are consistent`() {
        assertEquals(JurisdictionDefinitions.all.size, JurisdictionDefinitions.parentsFirst(JurisdictionDefinitions.all).size)
    }
}
