package app.myliberty.easy_records.cucumber.fixtures.platform

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionEntity
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.JurisdictionTaxTypeEntity
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.JurisdictionTaxTypeRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxCode
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeEntity
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeRepository
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Component
import java.util.UUID

// Links come from code and the API cannot create them, so a scenario's links are written straight to the table. The code
// is the jurisdiction code and the tax type code joined, and must exist as a JurisdictionTaxCode.
@Component
class JurisdictionTaxTypeFixtureBuilder(
  private val jurisdictionTaxTypeRepository: JurisdictionTaxTypeRepository,
  private val jurisdictionRepository: JurisdictionRepository,
  private val taxTypeRepository: TaxTypeRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val cacheManager: CacheManager,
) {

  fun link(taxTypeId: UUID, jurisdictionId: UUID): UUID =
    schemaScopedRunner.run(JurisdictionTaxTypeEntity::class.java) {
      val jurisdictionCode = jurisdictionRepository.findById(jurisdictionId).orElseThrow().code
      val taxTypeCode = taxTypeRepository.findById(taxTypeId).orElseThrow().code
      val existing = jurisdictionTaxTypeRepository.findAll()
        .firstOrNull { it.taxTypeId == taxTypeId && it.jurisdictionId == jurisdictionId }
      val link = existing ?: jurisdictionTaxTypeRepository.save(
        JurisdictionTaxTypeEntity(
          taxTypeId = taxTypeId,
          jurisdictionId = jurisdictionId,
          code = JurisdictionTaxCode.valueOf("${jurisdictionCode}_${taxTypeCode.code}"),
        )
      ).also { cacheManager.getCache(CacheNames.JURISDICTION_TAX_TYPE)?.clear() }
      checkNotNull(link.id)
    }

  fun stop(taxTypeId: UUID, jurisdictionId: UUID) {
    schemaScopedRunner.run(JurisdictionTaxTypeEntity::class.java) {
      val link = jurisdictionTaxTypeRepository.findAll()
        .first { it.taxTypeId == taxTypeId && it.jurisdictionId == jurisdictionId }
      link.active = false
      jurisdictionTaxTypeRepository.save(link)
      cacheManager.getCache(CacheNames.JURISDICTION_TAX_TYPE)?.clear()
    }
  }
}
