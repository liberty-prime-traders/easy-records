package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.PlatformDataSeeder
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDefinitions
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

@Component
@TransactionalOnPlatformSchema
@Order(PlatformDataSeeder.TAX_TYPE)
class TaxTypeSeeder(
    private val taxTypeRepository: TaxTypeRepository
) : PlatformDataSeeder {

    override fun seed() {
        val existingByCode = taxTypeRepository.findAll().associateBy { it.code }
        val driftedTaxTypes = TaxTypeDefinitions.all.mapNotNull { definition ->
            existingByCode[definition.code]?.takeIf {
                it.name != definition.name || it.description != definition.description
            }?.also {
                it.name = definition.name
                it.description = definition.description
            }
        }
        if (driftedTaxTypes.isNotEmpty()) taxTypeRepository.saveAll(driftedTaxTypes)
        val missingTaxTypes = TaxTypeDefinitions.all
            .filter { it.code !in existingByCode }
            .map {
                TaxTypeEntity(
                    name = it.name,
                    description = it.description,
                    calculationMethod = it.calculationMethod,
                    taxRecoveryType = it.taxRecoveryType,
                    taxApplicationLevel = it.taxApplicationLevel,
                    taxTriggers = it.taxTriggers,
                    code = it.code
                )
            }
        if (missingTaxTypes.isNotEmpty()) taxTypeRepository.saveAll(missingTaxTypes)
    }
}
