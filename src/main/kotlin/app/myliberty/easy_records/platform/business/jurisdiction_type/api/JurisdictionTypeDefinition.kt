package app.myliberty.easy_records.platform.business.jurisdiction_type.api

data class JurisdictionTypeDefinition(val code: String, val name: String, val description: String? = null)

object JurisdictionTypeDefinitions {

    val COUNTRY = JurisdictionTypeDefinition(code = "COUNTRY", name = "Country")

    val all: List<JurisdictionTypeDefinition> = listOf(COUNTRY)
}
