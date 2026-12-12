package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.configuration.session.ServiceAccountContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.module.SignupTemplate
import app.myliberty.easy_records.cucumber.support.TestUserRegistry
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.organizations.business.core.accounting_config.AccountingModuleLifecycle
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.platform.business.module.ModuleGrantRepository
import app.myliberty.easy_records.platform.business.module.api.ModuleGrantService
import app.myliberty.easy_records.platform.business.module.api.ModuleResolver
import app.myliberty.easy_records.platform.business.organization.OrganizationCache
import app.myliberty.easy_records.platform.business.organization.api.OrganizationDto
import app.myliberty.easy_records.util.enums.ServiceAccount
import org.springframework.stereotype.Component

@Component
class ModuleStateSeeder(
  private val organizationCache: OrganizationCache,
  private val moduleGrantRepository: ModuleGrantRepository,
  private val moduleGrantService: ModuleGrantService,
  private val moduleResolver: ModuleResolver,
  private val accountingModuleLifecycle: AccountingModuleLifecycle,
  private val locationService: LocationService,
  private val orgDefaultPriceBasisTestWriter: OrgDefaultPriceBasisTestWriter,
) {

  // Grants survive the reset, but the accounts and accounting configuration that activation seeds do not.
  fun seedAccountingData() {
    runInTestOrganization { accountingModuleLifecycle.onActivate() }
  }

  // Sets up state without a request, so the step does not depend on who the scenario is acting as.
  @TransactionalOnPlatformSchema
  fun activateOrganizationModule(module: Module) {
    runInTestOrganization { organization -> moduleGrantService.activateOrganizationModule(organization.id, module) }
  }

  // Replaces the seeded rows with one open row from long ago, so sales dated today or earlier read prices that way.
  fun setPriceBasis(module: Module, direction: TaxDirection, priceBasis: PriceBasis) {
    runInTestOrganization { orgDefaultPriceBasisTestWriter.replaceWithOpenRow(module, direction, priceBasis) }
  }

  @TransactionalOnPlatformSchema
  fun restoreDefaultModules() {
    runInTestOrganization { organization ->
      moduleGrantRepository.deleteAll(moduleGrantRepository.findByOrganizationIdOrderByCreatedOnDesc(organization.id))
      moduleResolver.evict(organization.id)
      moduleGrantService.grantOrganizationDefaults(organization.id, SignupTemplate.RETAIL_SHOP.defaultModules)
      locationService.getAllLocationDtos().forEach { location ->
        moduleGrantService.grantLocationDefaults(
          organization.id,
          location.id,
          location.locationType.defaultModules,
          location.locationType.allowedModules
        )
      }
    }
  }

  private fun runInTestOrganization(action: (OrganizationDto) -> Unit) {
    val organization = checkNotNull(
      organizationCache.getAllOrganizations().find { it.subdomain == BoilerPlateDataInitializer.SUBDOMAIN }
    ) { "Test organization was not created" }
    ServiceAccountContext.runWithServiceAccount<Unit>(ServiceAccount.RECORD_INITIALIZER) {
      SessionContextProvider.initOrganization(organization)
      SessionContextProvider.initSystemUser(checkNotNull(TestUserRegistry.platformAdminUserId))
      try {
        action(organization)
      } finally {
        SessionContextProvider.clear()
      }
    }
  }
}
