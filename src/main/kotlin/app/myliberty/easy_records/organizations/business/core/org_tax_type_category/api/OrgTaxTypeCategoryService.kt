package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.OrgTaxTypeCategoryRepository
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryService
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateService
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.DisplayFormatters
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

// Organizations never add or remove these rows: they follow the platform tax type's supported set.
@Service
@TransactionalOnOrganizationSchema
class OrgTaxTypeCategoryService(
    private val orgTaxTypeCategoryRepository: OrgTaxTypeCategoryRepository,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxRateService: TaxRateService,
    private val taxCategoryReferences: TaxCategoryReferences,
    private val orgTaxTypeDefaultCategoryService: ObjectProvider<OrgTaxTypeDefaultCategoryService>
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

    // Idempotent: a category that already has an open row is skipped, so it can be re-run for an unreachable organization.
    fun createMissingCategories(jurisdictionTaxTypeIds: Collection<UUID>, taxCategories: Set<TaxCategory>) {
        val orgJurisdictionTaxTypeIds = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.jurisdictionTaxTypeId in jurisdictionTaxTypeIds }
            .map { it.id }
        if (orgJurisdictionTaxTypeIds.isEmpty()) return
        val openTaxCategoriesByOrgTaxType = orgTaxTypeCategoryRepository
            .findAllByOrgJurisdictionTaxTypeIdIn(orgJurisdictionTaxTypeIds)
            .filter { it.endDate == null }
            .groupBy({ it.orgJurisdictionTaxTypeId }, { it.taxCategory })
        val today = DateTimes.Local.Now.organization()
        orgJurisdictionTaxTypeIds.forEach { orgJurisdictionTaxTypeId ->
            val missingTaxCategories = taxCategories - openTaxCategoriesByOrgTaxType[orgJurisdictionTaxTypeId].orEmpty().toSet()
            createCategories(orgJurisdictionTaxTypeId, missingTaxCategories, today)
        }
    }

    fun syncWithSupportedTaxCategories() {
        orgJurisdictionTaxTypeFetcher.getAllDtos().map { it.jurisdictionTaxTypeId }.distinct()
            .forEach { jurisdictionTaxTypeId ->
                createMissingCategories(
                    listOf(jurisdictionTaxTypeId),
                    jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId)
                )
            }
    }

    // Rows end on the day the platform removes the category; only call this once nothing current or future references them.
    fun terminateOpenCategories(jurisdictionTaxTypeIds: Collection<UUID>, taxCategories: Set<TaxCategory>) {
        val orgJurisdictionTaxTypeIds = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.jurisdictionTaxTypeId in jurisdictionTaxTypeIds }
            .map { it.id }
        if (orgJurisdictionTaxTypeIds.isEmpty()) return
        val today = DateTimes.Local.Now.organization()
        orgTaxTypeCategoryRepository.findAllByOrgJurisdictionTaxTypeIdIn(orgJurisdictionTaxTypeIds)
            .filter { it.endDate == null && it.taxCategory in taxCategories }
            .forEach { it.endDate = maxOf(today, it.startDate) }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun countCurrentOrFutureReferences(
        jurisdictionTaxTypeIds: Collection<UUID>,
        taxCategories: Set<TaxCategory>
    ): Map<TaxCategory, List<TaxCategoryReferenceSummary>> {
        val orgJurisdictionTaxTypeIds = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .filter { it.jurisdictionTaxTypeId in jurisdictionTaxTypeIds }
            .map { it.id }
        if (orgJurisdictionTaxTypeIds.isEmpty()) return emptyMap()
        val rows = orgTaxTypeCategoryRepository.findAllByOrgJurisdictionTaxTypeIdIn(orgJurisdictionTaxTypeIds)
            .filter { it.taxCategory in taxCategories }
        val summariesByCategoryId = taxCategoryReferences.summarize(rows.map { requireNotNull(it.id) }, DateTimes.Local.Now.organization())
        return rows.groupBy { it.taxCategory }
            .mapValues { (_, taxCategoryRows) ->
                taxCategoryRows
                    .flatMap { summariesByCategoryId[requireNotNull(it.id)].orEmpty() }
                    .groupBy { it.kind to it.itemNoun }
                    .map { (kindAndNouns, summaries) ->
                        TaxCategoryReferenceSummary(kindAndNouns.first, summaries.sumOf { it.count }, kindAndNouns.second)
                    }
                    .sortedBy { it.kind.ordinal }
            }
            .filterValues { it.isNotEmpty() }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAll(): List<OrgTaxTypeCategoryResponseDto> {
        val today = DateTimes.Local.Now.organization()
        val rows = orgTaxTypeCategoryRepository.findAll()
        val categoryIdsWithCurrentOrFutureRate = taxRateService.findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(today)
        val currentRateByCategoryId = taxRateService.findActiveRatesByOrgTaxTypeCategoryId(today)
        val summariesByCategoryId = taxCategoryReferences.summarize(rows.map { requireNotNull(it.id) }, today)
        val defaultService = orgTaxTypeDefaultCategoryService.getObject()
        val currentDefaultCategoryByOrgTaxTypeId = rows.map { it.orgJurisdictionTaxTypeId }.distinct()
            .associateWith { defaultService.findDefaultCategoryForDate(it, today) }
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
                offered = row.endDate == null && isOffered(row.taxCategory, categoryId in categoryIdsWithCurrentOrFutureRate),
                currentRatePercentage = currentRate?.ratePercentage,
                currentRateFlatAmount = currentRate?.rateFlatAmount,
                currentDefault = categoryIsOpen && categoryIsTodaysDefault,
                usedBy = summariesByCategoryId[categoryId].orEmpty()
                    .filter { it.kind == TaxCategoryReferenceKind.OVERRIDE }
                    .map { TaxCategoryUsage(pluralizedNoun(it), it.count) }
            )
        }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findOpenCategoryIdsWithoutCurrentRate(asOfDate: LocalDate): Set<UUID> {
        val categoryIdsWithCurrentRate = taxRateService.findActiveRatesByOrgTaxTypeCategoryId(asOfDate).keys
        return orgTaxTypeCategoryRepository.findAll()
            .filter { it.endDate == null && it.taxCategory.carriesRate && it.id !in categoryIdsWithCurrentRate }
            .mapTo(HashSet()) { requireNotNull(it.id) }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun offeredTaxCategories(orgJurisdictionTaxTypeId: UUID): Set<TaxCategory> {
        val categoryIdsWithCurrentOrFutureRate =
            taxRateService.findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(DateTimes.Local.Now.organization())
        return orgTaxTypeCategoryRepository.findAllByOrgJurisdictionTaxTypeIdIn(listOf(orgJurisdictionTaxTypeId))
            .filter { it.endDate == null }
            .filter { isOffered(it.taxCategory, requireNotNull(it.id) in categoryIdsWithCurrentOrFutureRate) }
            .mapTo(HashSet()) { it.taxCategory }
    }

    private fun pluralizedNoun(overrideSummary: TaxCategoryReferenceSummary): String {
        val itemNoun = requireNotNull(overrideSummary.itemNoun) {
            "An OVERRIDE summary carries the item noun of its product folder."
        }
        return DisplayFormatters.pluralize(itemNoun, BigDecimal.valueOf(overrideSummary.count))
    }

    private fun isOffered(taxCategory: TaxCategory, hasCurrentOrFutureRate: Boolean): Boolean =
        !taxCategory.carriesRate || hasCurrentOrFutureRate
}
