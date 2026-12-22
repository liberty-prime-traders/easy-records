package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryRepository
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class OrgTaxTypeCategoryFetcher(
    private val orgTaxTypeCategoryRepository: OrgTaxTypeCategoryRepository
) {

    fun getTaxCategoryByIds(orgTaxTypeCategoryIds: Collection<UUID>): Map<UUID, TaxCategory> =
        orgTaxTypeCategoryRepository.findAllById(orgTaxTypeCategoryIds.toSet())
            .associate { it.requiredId() to it.taxCategory }

    fun requireOpenCategoryId(orgJurisdictionTaxTypeId: UUID, taxCategory: TaxCategory): UUID =
        orgTaxTypeCategoryRepository.findOpenCategoryId(orgJurisdictionTaxTypeId, taxCategory)
            ?: throw LibertyGenericException("This tax type does not have the ${taxCategory.label} tax category")
}
