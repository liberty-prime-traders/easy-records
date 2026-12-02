package app.myliberty.easy_records.organizations.business.core.accounting_config

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.account.api.CoaDefaultsInserter
import app.myliberty.easy_records.organizations.business.core.accounting_config.api.OrgAccountingConfigService
import app.myliberty.easy_records.platform.business.module.api.ModuleLifecycle
import org.springframework.stereotype.Service

@Service
@TransactionalOnOrganizationSchema
class AccountingModuleLifecycle(
    private val coaDefaultsInserter: CoaDefaultsInserter,
    private val orgAccountingConfigService: OrgAccountingConfigService,
) : ModuleLifecycle {

    override val module = Module.ACCOUNTING

    override fun onActivate() {
        coaDefaultsInserter.seed()
        orgAccountingConfigService.initialize()
    }
}
