package app.myliberty.easy_records.platform.business.jurisdiction.api

import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinition
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinitions

// The code is an ISO 3166 code and never changes once seeded.
data class JurisdictionDefinition(
    val code: String,
    val name: String,
    val type: JurisdictionTypeDefinition,
    val parentCode: String? = null
)

object JurisdictionDefinitions {

    val KENYA = JurisdictionDefinition(code = "KE", name = "Kenya", type = JurisdictionTypeDefinitions.COUNTRY)

    val all: List<JurisdictionDefinition> = listOf(KENYA)

    fun parentsFirst(definitions: List<JurisdictionDefinition>): List<JurisdictionDefinition> {
        val definedCodes = definitions.map { it.code }.toSet()
        definitions.forEach { definition ->
            check(definition.parentCode == null || definition.parentCode in definedCodes) {
                "Parent ${definition.parentCode} of ${definition.code} is not defined"
            }
        }
        val ordered = mutableListOf<JurisdictionDefinition>()
        var waiting = definitions
        while (waiting.isNotEmpty()) {
            val orderedCodes = ordered.map { it.code }.toSet()
            val (ready, stillWaiting) = waiting.partition { it.parentCode == null || it.parentCode in orderedCodes }
            check(ready.isNotEmpty()) { "Jurisdictions ${stillWaiting.joinToString { it.code }} are each other's ancestors" }
            ordered += ready
            waiting = stillWaiting
        }
        return ordered
    }
}
