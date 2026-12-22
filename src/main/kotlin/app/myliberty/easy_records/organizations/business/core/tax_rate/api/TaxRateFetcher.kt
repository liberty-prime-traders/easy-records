package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCoverage
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCoverageResult
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateEntity
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class TaxRateFetcher(
    private val taxRateCache: TaxRateCache,
    private val taxRateRepository: TaxRateRepository,
    private val taxRateMapper: TaxRateMapper,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher
) {

    fun getAll(): Collection<TaxRateResponseDto> {
        val platformIndex = jurisdictionTaxTypeFetcher.buildIndex()
        val parentMap = orgJurisdictionTaxTypeFetcher.getAllDtos().associateBy { it.id }
        val taxRateDtos = taxRateCache.getAll()
        val taxCategoryById = orgTaxTypeCategoryFetcher
            .getTaxCategoryByIds(taxRateDtos.mapNotNull { it.orgTaxTypeCategoryId })
        return taxRateDtos.map { taxRateDto ->
            val parent = parentMap[taxRateDto.orgJurisdictionTaxTypeId]
            val taxLabel = parent?.let { platformIndex[it.jurisdictionTaxTypeId]?.label }
            val parentIsActive = parent?.status == OrgJurisdictionTaxTypeStatus.ACTIVE
            val taxCategory = taxRateDto.orgTaxTypeCategoryId?.let { taxCategoryById.getValue(it) }
            taxRateMapper.toResponseDto(taxRateDto, taxCategory, taxLabel, parentIsActive)
        }
    }

    // Rates of transaction-level tax types carry no category; at most one is open per org tax type on a date.
    fun findActiveTransactionRateForDate(date: LocalDate): Map<UUID, ActiveTaxRateDto> =
        taxRateRepository.findActiveWholeTransactionRatesByDate(date)
            .associate { it.orgJurisdictionTaxTypeId to toActiveTaxRateDto(it) }

    fun findActiveRatesByOrgTaxTypeCategoryId(date: LocalDate): Map<UUID, ActiveTaxRateDto> =
        taxRateRepository.findActiveCategoryRatesByDate(date)
            .mapNotNull { taxRateEntity ->
                taxRateEntity.orgTaxTypeCategoryId?.let { it to toActiveTaxRateDto(taxRateEntity) }
            }
            .toMap()

    fun findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date: LocalDate): Set<UUID> =
        taxRateRepository.findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date).toSet()

    // A requirement is met when its category has a rate on coveredFromDate and on every day after it. A requirement
    // with a gap maps to the first day without a rate.
    fun findFirstUncoveredDates(
        requirements: Collection<RateCoverageRequirement>
    ): Map<RateCoverageRequirement, LocalDate> {
        if (requirements.isEmpty()) return emptyMap()
        val ratesByCategoryId = taxRateRepository
            .findAllByOrgTaxTypeCategoryIdIn(requirements.map { it.orgTaxTypeCategoryId }.toSet())
            .groupBy { requireNotNull(it.orgTaxTypeCategoryId) }
        val firstUncoveredDateByRequirement = HashMap<RateCoverageRequirement, LocalDate>()
        requirements.forEach { requirement ->
            val ratesOfCategory = ratesByCategoryId[requirement.orgTaxTypeCategoryId].orEmpty()
            val coverage = TaxRateCoverage.coverageFrom(ratesOfCategory, requirement.coveredFromDate)
            if (coverage is TaxRateCoverageResult.GapStartingOn) {
                firstUncoveredDateByRequirement[requirement] = coverage.firstUncoveredDate
            }
        }
        return firstUncoveredDateByRequirement
    }

    private fun toActiveTaxRateDto(taxRateEntity: TaxRateEntity) = ActiveTaxRateDto(
        ratePercentage = taxRateEntity.ratePercentage,
        rateFlatAmount = taxRateEntity.rateFlatAmount,
        taxIsBilledToCustomerSeparately = taxRateEntity.taxIsBilledToCustomerSeparately,
        taxIsIncludedInTaxableAmount = taxRateEntity.taxIsIncludedInTaxableAmount
    )
}
