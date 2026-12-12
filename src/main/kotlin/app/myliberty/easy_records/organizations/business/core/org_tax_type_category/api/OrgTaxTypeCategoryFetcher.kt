package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryMapper
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryRepository
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class OrgTaxTypeCategoryFetcher(
    private val orgTaxTypeCategoryRepository: OrgTaxTypeCategoryRepository,
    private val orgTaxTypeCategoryMapper: OrgTaxTypeCategoryMapper
) {

    fun getAll(): List<OrgTaxTypeCategoryDto> =
        orgTaxTypeCategoryRepository.findAll().map { orgTaxTypeCategoryMapper.toDto(it) }

    fun getTaxCategoryById(): Map<UUID, TaxCategory> =
        orgTaxTypeCategoryRepository.findAll().associate { requireNotNull(it.id) to it.taxCategory }

    fun requireOpenCategoryId(orgJurisdictionTaxTypeId: UUID, taxCategory: TaxCategory): UUID =
        orgTaxTypeCategoryRepository
            .findByOrgJurisdictionTaxTypeIdAndTaxCategoryAndEndDateIsNull(orgJurisdictionTaxTypeId, taxCategory)
            ?.id
            ?: throw LibertyGenericException("This tax type does not have the ${taxCategory.name} tax category")
}
