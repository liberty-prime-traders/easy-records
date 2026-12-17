package app.myliberty.easy_records.cucumber.fixtures.platform

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.PlatformKey
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionEntity
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionRepository
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Component
import java.util.UUID

// Jurisdictions come from code and the API cannot create them, so a scenario's jurisdictions are written straight to the
// table. The reset keeps the seeded rows, so a seeded name (Kenya) resolves to the seeded row and its real code. Any
// other name gets its upper-cased name as code; a test name is never an ISO code.
@Component
class JurisdictionFixtureBuilder(
  private val jurisdictionRepository: JurisdictionRepository,
  private val schemaScopedRunner: SchemaScopedRunner,
  private val cacheManager: CacheManager,
  private val injectContext: InjectContext,
) {

  fun createNamed(name: String, parentJurisdictionId: UUID? = null): UUID =
    schemaScopedRunner.run(JurisdictionEntity::class.java) {
      val existing = jurisdictionRepository.findAll().firstOrNull { it.name == name }
      val jurisdiction = existing ?: jurisdictionRepository.save(
        JurisdictionEntity(
          name = name,
          jurisdictionTypeId = injectContext.get(PlatformKey.JURISDICTION_TYPE),
          parentJurisdictionId = parentJurisdictionId,
          code = name.uppercase().filter { it.isLetterOrDigit() }.take(10),
        )
      ).also { cacheManager.getCache(CacheNames.JURISDICTION)?.clear() }
      checkNotNull(jurisdiction.id)
    }
}
