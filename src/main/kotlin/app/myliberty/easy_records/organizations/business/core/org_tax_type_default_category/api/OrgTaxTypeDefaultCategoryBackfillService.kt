package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

// Short-lived: deleted with the admin data fix once every organization has run it.
@Service
@TransactionalOnOrganizationSchema
class OrgTaxTypeDefaultCategoryBackfillService(
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService,
    private val orgTaxTypeDefaultCategoryService: OrgTaxTypeDefaultCategoryService
) {

    fun backfillMissingDefaults() {
        orgTaxTypeCategoryService.syncWithSupportedTaxCategories()
        val orgJurisdictionTaxTypeIdsWithDefault = orgTaxTypeDefaultCategoryRepository.findAll()
            .map { it.orgJurisdictionTaxTypeId }
            .toSet()
        val orgJurisdictionTaxTypesWithoutDefault = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.id !in orgJurisdictionTaxTypeIdsWithDefault }
            .filterNot { appliesToWholeTransaction(it.jurisdictionTaxTypeId) }
        val startDate = DateTimes.Local.Now.organization()
        val initialDefaults = orgJurisdictionTaxTypesWithoutDefault.map { orgJurisdictionTaxType ->
            OrgTaxTypeInitialDefault(
                orgJurisdictionTaxTypeId = orgJurisdictionTaxType.id,
                taxCategory = backfillTaxCategoryOf(orgJurisdictionTaxType.jurisdictionTaxTypeId),
                startDate = startDate
            )
        }
        orgTaxTypeDefaultCategoryService.createInitialRows(initialDefaults)
    }

    private fun backfillTaxCategoryOf(jurisdictionTaxTypeId: UUID): TaxCategory {
        val supportedTaxCategories = jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)
        return when {
            TaxCategory.STANDARD in supportedTaxCategories -> TaxCategory.STANDARD
            supportedTaxCategories.size == 1 -> supportedTaxCategories.single()
            else -> throw LibertyGenericException("Choose the default tax category")
        }
    }

    private fun appliesToWholeTransaction(jurisdictionTaxTypeId: UUID): Boolean =
        jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId) == TaxApplicationLevel.TRANSACTION
}
