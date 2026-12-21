package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryMapper
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.DateTimes
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class OrgTaxTypeDefaultCategoryFetcher(
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository,
    private val orgTaxTypeDefaultCategoryMapper: OrgTaxTypeDefaultCategoryMapper,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher
) {

    fun getAll(): List<OrgTaxTypeDefaultCategoryResponseDto> =
        toResponseDtos(orgTaxTypeDefaultCategoryRepository.findAll())

    fun findDefaultCategoryForDate(orgJurisdictionTaxTypeId: UUID, date: LocalDate): TaxCategory? =
        findDefaultCategoriesForDate(listOf(orgJurisdictionTaxTypeId), date)[orgJurisdictionTaxTypeId]

    fun findDefaultCategoriesForDate(orgJurisdictionTaxTypeIds: Collection<UUID>, date: LocalDate): Map<UUID, TaxCategory> {
        if (orgJurisdictionTaxTypeIds.isEmpty()) return emptyMap()
        val coveringRows = orgTaxTypeDefaultCategoryRepository.findAllCoveringDate(orgJurisdictionTaxTypeIds, date)
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryByIds(coveringRows.map { it.orgTaxTypeCategoryId })
        return coveringRows.associate { it.orgJurisdictionTaxTypeId to taxCategoryById.getValue(it.orgTaxTypeCategoryId) }
    }

    fun toResponseDtos(defaultCategories: List<OrgTaxTypeDefaultCategoryEntity>): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryByIds(defaultCategories.map { it.orgTaxTypeCategoryId })
        val today = DateTimes.Local.Now.organization()
        return defaultCategories
            .sortedByDescending { it.startDate }
            .map { orgTaxTypeDefaultCategoryMapper.toResponseDto(
                it, taxCategoryById.getValue(it.orgTaxTypeCategoryId), today
            ) }
    }
}
