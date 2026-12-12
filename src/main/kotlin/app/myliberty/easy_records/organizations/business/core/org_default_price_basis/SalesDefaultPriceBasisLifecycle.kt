package app.myliberty.easy_records.organizations.business.core.org_default_price_basis

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.OrgDefaultPriceBasisService
import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.module.api.ModuleLifecycle
import app.myliberty.easy_records.util.business.DateTimes
import org.springframework.stereotype.Service

@Service
@TransactionalOnOrganizationSchema
class SalesDefaultPriceBasisLifecycle(
    private val orgDefaultPriceBasisService: OrgDefaultPriceBasisService
) : ModuleLifecycle {

    override val module = Module.SALES

    override fun onActivate() {
        orgDefaultPriceBasisService.seedForGrantedModule(module, DateTimes.Local.Now.organization())
    }
}
