package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryMapper
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.RateCoverageRequirement
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateFetcher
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
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val taxRateFetcher: TaxRateFetcher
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

    fun toResponseDtos(
        orgTaxTypeDefaultCategoryEntities: List<OrgTaxTypeDefaultCategoryEntity>
    ): List<OrgTaxTypeDefaultCategoryResponseDto> {
        val taxCategoryById = orgTaxTypeCategoryFetcher
            .getTaxCategoryByIds(orgTaxTypeDefaultCategoryEntities.map { it.orgTaxTypeCategoryId })
        val today = DateTimes.Local.Now.organization()
        val activeOrgTaxTypeIds = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.status == OrgJurisdictionTaxTypeStatus.ACTIVE }
            .mapTo(HashSet()) { it.id }
        val requirementByDefaultCategory = orgTaxTypeDefaultCategoryEntities
            .filter { it.orgJurisdictionTaxTypeId in activeOrgTaxTypeIds }
            .filter { DefaultCategoryStatus.of(it.startDate, it.endDate, today) != DefaultCategoryStatus.ENDED }
            .filter { taxCategoryById.getValue(it.orgTaxTypeCategoryId).carriesRate }
            .associateWith { RateCoverageRequirement(it.orgTaxTypeCategoryId, firstDayInForce(it, today)) }
        val requirementsWithAGap = taxRateFetcher
            .findFirstUncoveredDates(requirementByDefaultCategory.values.toList())
            .keys
        return orgTaxTypeDefaultCategoryEntities
            .sortedByDescending { it.startDate }
            .map { orgTaxTypeDefaultCategoryMapper.toResponseDto(
                it,
                taxCategoryById.getValue(it.orgTaxTypeCategoryId),
                today,
                requirementByDefaultCategory[it] in requirementsWithAGap
            ) }
    }

    private fun firstDayInForce(defaultCategory: OrgTaxTypeDefaultCategoryEntity, today: LocalDate): LocalDate =
        if (defaultCategory.startDate.isAfter(today)) defaultCategory.startDate else today
}
