package app.myliberty.easy_records.organizations.business.core.org_default_price_basis

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface OrgDefaultPriceBasisRepository : JpaRepository<OrgDefaultPriceBasisEntity, UUID> {

    fun findAllByModuleAndDirection(module: Module, direction: TaxDirection): List<OrgDefaultPriceBasisEntity>
}
