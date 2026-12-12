package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.configuration.session.withOrganizationSession
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.organization.api.OrganizationService
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

// Organization data sits in separate schemas, so every organization is visited; this runs only when the level changes.
@Component
class TaxApplicationLevelLock(
    private val organizationService: OrganizationService,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher
) {

    fun requireNoOrgTaxTypes(taxTypeId: UUID, taxTypeName: String) {
        val jurisdictionTaxTypeIds = jurisdictionTaxTypeFetcher.getIdsByTaxTypeId(taxTypeId)
        if (jurisdictionTaxTypeIds.isEmpty()) return
        val organizationNamesInUse = organizationService.getAllOrganizationDtos()
            .filter { it.schemaName != null }
            .filter { organization ->
                withOrganizationSession(organization) {
                    orgJurisdictionTaxTypeFetcher.existsForJurisdictionTaxTypes(jurisdictionTaxTypeIds)
                }
            }
            .map { it.name }
        if (organizationNamesInUse.isEmpty()) return
        val organizationsText = organizationNamesInUse.joinToString(", ")
        throw LibertyGenericException(
            "$taxTypeName is in use by $organizationsText, so its application level cannot be changed"
        )
    }
}
