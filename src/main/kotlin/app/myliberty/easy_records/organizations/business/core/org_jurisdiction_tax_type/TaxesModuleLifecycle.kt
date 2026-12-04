package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.platform.business.module.api.ModuleLifecycle
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class TaxesModuleLifecycle(
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
) : ModuleLifecycle {

    override val module = Module.TAXES

    override fun checkRemovable() {
        if (orgJurisdictionTaxTypeFetcher.getAllDtos().any { it.status == OrgJurisdictionTaxTypeStatus.ACTIVE }) {
            throw LibertyGenericException("Taxes cannot be deactivated while tax types are active")
        }
    }
}
