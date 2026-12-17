package app.myliberty.easy_records.cucumber.fixtures.platform

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.platform.business.jurisdiction_type.JurisdictionTypeEntity
import app.myliberty.easy_records.platform.business.jurisdiction_type.JurisdictionTypeRepository
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Component
import java.util.UUID

// Jurisdiction types come from code and the API cannot create them, so a scenario's types are written straight to the
// table. The reset keeps the seeded rows, so a name that is already seeded (Country) resolves to the seeded row.
@Component
class JurisdictionTypeFixtureBuilder(
  private val jurisdictionTypeRepository: JurisdictionTypeRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val cacheManager: CacheManager,
) {

  fun createNamed(name: String): UUID = schemaScopedRunner.run(JurisdictionTypeEntity::class.java) {
    val existing = jurisdictionTypeRepository.findAll().firstOrNull { it.name == name }
    val jurisdictionType = existing ?: jurisdictionTypeRepository.save(
      JurisdictionTypeEntity(name = name, code = name.uppercase().filter { it.isLetterOrDigit() }.take(20))
    ).also { cacheManager.getCache(CacheNames.JURISDICTION_TYPE)?.clear() }
    checkNotNull(jurisdictionType.id)
  }
}
