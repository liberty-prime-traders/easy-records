package app.myliberty.easy_records.platform.business.jurisdiction_tax_type

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.PlatformDataSeeder
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxDefinitions
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

@Component
@TransactionalOnPlatformSchema
@Order(PlatformDataSeeder.JURISDICTION_TAX_TYPE)
class JurisdictionTaxTypeSeeder(
    private val jurisdictionTaxTypeRepository: JurisdictionTaxTypeRepository,
    private val jurisdictionFetcher: JurisdictionFetcher,
    private val taxTypeFetcher: TaxTypeFetcher
) : PlatformDataSeeder {

    override fun seed() {
        val jurisdictionIdsByCode = jurisdictionFetcher.getIdsByCode()
        val taxTypeIdsByCode = taxTypeFetcher.getIdsByCode()
        val existingCodes = jurisdictionTaxTypeRepository.findAll().map { it.code }.toSet()
        val missingLinks = JurisdictionTaxDefinitions.all
            .filter { it.code !in existingCodes }
            .map { definition ->
                JurisdictionTaxTypeEntity(
                    taxTypeId = checkNotNull(taxTypeIdsByCode[definition.taxTypeCode]) {
                        "Tax type ${definition.taxTypeCode} must be seeded before ${definition.code}"
                    },
                    jurisdictionId = checkNotNull(jurisdictionIdsByCode[definition.jurisdiction.code]) {
                        "Jurisdiction ${definition.jurisdiction.code} must be seeded before ${definition.code}"
                    },
                    code = definition.code
                )
            }
        if (missingLinks.isNotEmpty()) jurisdictionTaxTypeRepository.saveAll(missingLinks)
    }
}
