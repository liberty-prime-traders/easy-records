package app.myliberty.easy_records.platform.business.jurisdiction_type

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.PlatformDataSeeder
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDefinitions
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

@Component
@TransactionalOnPlatformSchema
@Order(PlatformDataSeeder.JURISDICTION_TYPE)
class JurisdictionTypeSeeder(
    private val jurisdictionTypeRepository: JurisdictionTypeRepository
) : PlatformDataSeeder {

    override fun seed() {
        val existingByCode = jurisdictionTypeRepository.findAll().associateBy { it.code }
        val driftedJurisdictionTypes = JurisdictionTypeDefinitions.all.mapNotNull { definition ->
            existingByCode[definition.code]?.takeIf {
                it.name != definition.name || it.description != definition.description
            }?.also {
                it.name = definition.name
                it.description = definition.description
            }
        }
        if (driftedJurisdictionTypes.isNotEmpty()) jurisdictionTypeRepository.saveAll(driftedJurisdictionTypes)
        val missingJurisdictionTypes = JurisdictionTypeDefinitions.all
            .filter { it.code !in existingByCode }
            .map { JurisdictionTypeEntity(name = it.name, description = it.description, code = it.code) }
        if (missingJurisdictionTypes.isNotEmpty()) jurisdictionTypeRepository.saveAll(missingJurisdictionTypes)
    }
}
