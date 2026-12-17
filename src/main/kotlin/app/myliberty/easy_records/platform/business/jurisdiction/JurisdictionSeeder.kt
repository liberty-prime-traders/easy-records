package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.PlatformDataSeeder
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDefinitions
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeFetcher
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

@Component
@TransactionalOnPlatformSchema
@Order(PlatformDataSeeder.JURISDICTION)
class JurisdictionSeeder(
    private val jurisdictionRepository: JurisdictionRepository,
    private val jurisdictionTypeFetcher: JurisdictionTypeFetcher
) : PlatformDataSeeder {

    override fun seed() {
        val existingJurisdictions = jurisdictionRepository.findAll()
        val jurisdictionIdsByCode = existingJurisdictions.associate { it.code to it.id }.toMutableMap()
        val driftedJurisdictions = existingJurisdictions.mapNotNull { existing ->
            JurisdictionDefinitions.all.find { it.code == existing.code }
                ?.takeIf { it.name != existing.name }
                ?.also { existing.name = it.name }
                ?.let { existing }
        }
        if (driftedJurisdictions.isNotEmpty()) jurisdictionRepository.saveAll(driftedJurisdictions)
        val jurisdictionTypeIdsByCode = jurisdictionTypeFetcher.getIdsByCode()
        JurisdictionDefinitions.parentsFirst(JurisdictionDefinitions.all)
            .filter { it.code !in jurisdictionIdsByCode }
            .forEach { definition ->
                val saved = jurisdictionRepository.save(
                    JurisdictionEntity(
                        name = definition.name,
                        jurisdictionTypeId = checkNotNull(jurisdictionTypeIdsByCode[definition.type.code]) {
                            "Jurisdiction type ${definition.type.code} must be seeded before jurisdiction ${definition.code}"
                        },
                        parentJurisdictionId = definition.parentCode?.let { parentCode ->
                            checkNotNull(jurisdictionIdsByCode[parentCode]) {
                                "Parent jurisdiction $parentCode must be seeded before ${definition.code}"
                            }
                        },
                        code = definition.code
                    )
                )
                jurisdictionIdsByCode[definition.code] = saved.id
            }
    }
}
