package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisEntity
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.OrgDefaultPriceBasisRepository
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import org.springframework.stereotype.Component
import java.time.LocalDate

@Component
class OrgDefaultPriceBasisTestWriter(private val orgDefaultPriceBasisRepository: OrgDefaultPriceBasisRepository) {

  @TransactionalOnOrganizationSchema
  fun replaceWithOpenRow(module: Module, direction: TaxDirection, priceBasis: PriceBasis) {
    orgDefaultPriceBasisRepository.deleteAll(orgDefaultPriceBasisRepository.findAllByModuleAndDirection(module, direction))
    orgDefaultPriceBasisRepository.flush()
    orgDefaultPriceBasisRepository.save(OrgDefaultPriceBasisEntity(module, direction, priceBasis, LocalDate.of(2000, 1, 1)))
  }
}
