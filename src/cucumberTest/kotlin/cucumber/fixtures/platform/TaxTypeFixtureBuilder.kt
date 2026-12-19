package app.myliberty.easy_records.cucumber.fixtures.platform

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeEntity
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeRepository
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeCode
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDefinitions
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Component
import java.util.UUID

// The reset empties tax_type between scenarios, so a scenario's tax types are written straight to the table. VAT and TOT
// take their production definitions; the other codes are valid but have no production definition, so the caller gives
// their settings.
@Component
class TaxTypeFixtureBuilder(
  private val taxTypeRepository: TaxTypeRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val cacheManager: CacheManager,
) {

  fun createNamed(
    name: String,
    calculationMethod: TaxCalculationMethod = TaxCalculationMethod.PERCENTAGE,
    taxRecoveryType: TaxRecoveryType = TaxRecoveryType.RECOVERABLE,
    taxApplicationLevel: TaxApplicationLevel = TaxApplicationLevel.LINE_ITEM,
  ): UUID = schemaScopedRunner.run(TaxTypeEntity::class.java) {
    val definition = TaxTypeDefinitions.all.firstOrNull { it.name == name }
    val taxType = taxTypeRepository.findAll().firstOrNull { it.name == name } ?: taxTypeRepository.save(
      TaxTypeEntity(
        name = name,
        description = definition?.description,
        calculationMethod = definition?.calculationMethod ?: calculationMethod,
        taxRecoveryType = definition?.taxRecoveryType ?: taxRecoveryType,
        taxApplicationLevel = definition?.taxApplicationLevel ?: taxApplicationLevel,
        taxTriggers = definition?.taxTriggers ?: setOf(TaxTrigger.SALE),
        code = codeFor(name),
      )
    ).also { cacheManager.getCache(CacheNames.TAX_TYPE)?.clear() }
    checkNotNull(taxType.id)
  }

  fun codeFor(name: String): TaxTypeCode = when (name) {
    "Stamp Duty" -> TaxTypeCode.STAMP_DUTY
    "Service Charge" -> TaxTypeCode.SVC
    else -> TaxTypeCode.valueOf(name.uppercase())
  }
}
