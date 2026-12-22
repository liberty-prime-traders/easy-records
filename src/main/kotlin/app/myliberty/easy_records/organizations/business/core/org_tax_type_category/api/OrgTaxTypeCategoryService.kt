package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryRepository
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.RateCoverageRequirement
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class OrgTaxTypeCategoryService(
    private val orgTaxTypeCategoryRepository: OrgTaxTypeCategoryRepository,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxCategoryReferences: TaxCategoryReferences,
    private val orgTaxTypeDefaultCategoryFetcher: OrgTaxTypeDefaultCategoryFetcher,
    private val taxRateFetcher: TaxRateFetcher
) {

    fun createCategories(orgJurisdictionTaxTypeId: UUID, taxCategories: Collection<TaxCategory>, startDate: LocalDate) {
        orgTaxTypeCategoryRepository.saveAll(
            taxCategories.map { taxCategory ->
                OrgTaxTypeCategoryEntity(
                    orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
                    taxCategory = taxCategory,
                    startDate = startDate
                )
            }
        )
    }

    fun syncWithSupportedTaxCategories() {
        val orgJurisdictionTaxTypes = orgJurisdictionTaxTypeFetcher.getAllDtos()
        if (orgJurisdictionTaxTypes.isEmpty()) return
        val openRowsByOrgTaxTypeId = orgTaxTypeCategoryRepository
            .findOpenCategories(orgJurisdictionTaxTypes.map { it.id })
            .filter { it.endDate == null }
            .groupBy { it.orgJurisdictionTaxTypeId }
        val supportedTaxCategoriesByOrgTaxTypeId = orgJurisdictionTaxTypes.associate {
            it.id to jurisdictionTaxTypeFetcher.getSupportedTaxCategories(it.jurisdictionTaxTypeId)
        }
        val today = DateTimes.Local.Now.organization()
        val unsupportedOpenRows = orgJurisdictionTaxTypes.flatMap { orgJurisdictionTaxType ->
            val supportedTaxCategories = supportedTaxCategoriesByOrgTaxTypeId.getValue(orgJurisdictionTaxType.id)
            val openRows = openRowsByOrgTaxTypeId[orgJurisdictionTaxType.id].orEmpty()
            openRows.filter { it.taxCategory !in supportedTaxCategories }
        }
        refuseWhenReferenced(unsupportedOpenRows, today)
        unsupportedOpenRows.forEach { it.endDate = maxOf(it.startDate, today.minusDays(1)) }
        orgJurisdictionTaxTypes.forEach { orgJurisdictionTaxType ->
            val supportedTaxCategories = supportedTaxCategoriesByOrgTaxTypeId.getValue(orgJurisdictionTaxType.id)
            val openRows = openRowsByOrgTaxTypeId[orgJurisdictionTaxType.id].orEmpty()
            val missingTaxCategories = supportedTaxCategories - openRows.map { it.taxCategory }.toSet()
            if (missingTaxCategories.isNotEmpty())
                createCategories(orgJurisdictionTaxType.id, missingTaxCategories, today)
        }
    }

    private fun refuseWhenReferenced(rowsToClose: List<OrgTaxTypeCategoryEntity>, today: LocalDate) {
        val summariesByCategoryId = taxCategoryReferences.summarize(rowsToClose.map { requireNotNull(it.id) }, today)
        val referencedDescriptions = rowsToClose
            .filter { requireNotNull(it.id) in summariesByCategoryId }
            .map { row ->
                val summaries = summariesByCategoryId.getValue(requireNotNull(row.id))
                val usages = summaries.joinToString { it.description() }
                "${row.taxCategory.label} ($usages)"
            }
        if (referencedDescriptions.isNotEmpty())
            throw LibertyGenericException(
                "These tax categories are no longer supported but are still in use: " +
                    "${referencedDescriptions.joinToString()}. Move their users to another category first"
            )
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAll(): List<OrgTaxTypeCategoryResponseDto> {
        val today = DateTimes.Local.Now.organization()
        val rows = orgTaxTypeCategoryRepository.findAll()
        val categoryIdsWithCurrentOrFutureRate = taxRateFetcher.findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(today)
        val currentRateByCategoryId = taxRateFetcher.findActiveRatesByOrgTaxTypeCategoryId(today)
        val summariesByCategoryId = taxCategoryReferences.summarize(
            rows.map { requireNotNull(it.id) },
            today,
            setOf(TaxCategoryReferenceKind.OVERRIDE)
        )
        val currentDefaultCategoryByOrgTaxTypeId = orgTaxTypeDefaultCategoryFetcher
            .findDefaultCategoriesForDate(rows.map { it.orgJurisdictionTaxTypeId }.distinct(), today)
        return rows.map { row ->
            val categoryId = requireNotNull(row.id)
            val currentRate = currentRateByCategoryId[categoryId]
            val categoryIsOpen = row.endDate == null
            val todaysDefault = currentDefaultCategoryByOrgTaxTypeId[row.orgJurisdictionTaxTypeId]
            val categoryIsTodaysDefault = todaysDefault == row.taxCategory
            OrgTaxTypeCategoryResponseDto(
                id = categoryId,
                orgJurisdictionTaxTypeId = row.orgJurisdictionTaxTypeId,
                taxCategory = row.taxCategory,
                startDate = row.startDate,
                endDate = row.endDate,
                offered = categoryIsOpen &&
                    isOffered(row.taxCategory, categoryId in categoryIdsWithCurrentOrFutureRate),
                currentRatePercentage = currentRate?.ratePercentage,
                currentRateFlatAmount = currentRate?.rateFlatAmount,
                currentDefault = categoryIsOpen && categoryIsTodaysDefault,
                usedBy = summariesByCategoryId[categoryId].orEmpty().map {
                    TaxCategoryUsage(it.pluralizedNoun(), it.count)
                }
            )
        }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findFirstDayWithoutRate(
        orgJurisdictionTaxTypeId: UUID,
        taxCategory: TaxCategory,
        fromDate: LocalDate
    ): LocalDate? {
        if (!taxCategory.carriesRate) return null
        val openCategory = orgTaxTypeCategoryRepository.findOpenCategories(listOf(orgJurisdictionTaxTypeId))
            .single { it.taxCategory == taxCategory }
        val requirement = RateCoverageRequirement(requireNotNull(openCategory.id), fromDate)
        return taxRateFetcher.findFirstUncoveredDates(listOf(requirement))[requirement]
    }

    private fun isOffered(taxCategory: TaxCategory, hasCurrentOrFutureRate: Boolean): Boolean =
        !taxCategory.carriesRate || hasCurrentOrFutureRate
}
