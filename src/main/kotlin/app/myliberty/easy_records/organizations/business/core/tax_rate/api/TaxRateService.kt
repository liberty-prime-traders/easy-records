package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryMessages
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferences
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateEntity
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateRepository
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateValidator
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class TaxRateService(
    private val taxRateMapper: TaxRateMapper,
    private val taxRateCache: TaxRateCache,
    private val taxRateValidator: TaxRateValidator,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxRateRepository: TaxRateRepository,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val taxCategoryReferences: TaxCategoryReferences
) {

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun getAll(): Collection<TaxRateResponseDto> {
        val platformIndex = jurisdictionTaxTypeFetcher.buildIndex()
        val parentMap = orgJurisdictionTaxTypeFetcher.getAllDtos().associateBy { it.id }
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryById()
        return taxRateCache.getAll().map { taxRateDto ->
            val parent = parentMap[taxRateDto.orgJurisdictionTaxTypeId]
            val taxLabel = parent?.let { platformIndex[it.jurisdictionTaxTypeId]?.label }
            val parentIsActive = parent?.status == OrgJurisdictionTaxTypeStatus.ACTIVE
            taxRateMapper.toResponseDto(
                taxRateDto,
                taxRateDto.orgTaxTypeCategoryId?.let { taxCategoryById.getValue(it) },
                taxLabel,
                parentIsActive
            )
        }
    }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findActiveRateForDate(date: LocalDate): Map<UUID, Map<TaxCategory, ActiveTaxRateDto>> {
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryById()
        return taxRateRepository.findActiveRateByDate(date)
            .filter { it.orgTaxTypeCategoryId != null }
            .groupBy { it.orgJurisdictionTaxTypeId }
            .mapValues { (_, rates) ->
                rates.associate { rate ->
                    val taxCategory = taxCategoryById.getValue(requireNotNull(rate.orgTaxTypeCategoryId))
                    taxCategory to toActiveTaxRateDto(rate)
                }
            }
    }

    // Rates of transaction-level tax types carry no category; at most one is open per org tax type on a date.
    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findActiveTransactionRateForDate(date: LocalDate): Map<UUID, ActiveTaxRateDto> =
        taxRateRepository.findActiveRateByDate(date)
            .filter { it.orgTaxTypeCategoryId == null }
            .associate { it.orgJurisdictionTaxTypeId to toActiveTaxRateDto(it) }

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findActiveRatesByOrgTaxTypeCategoryId(date: LocalDate): Map<UUID, ActiveTaxRateDto> =
        taxRateRepository.findActiveRateByDate(date)
            .mapNotNull { rate -> rate.orgTaxTypeCategoryId?.let { it to toActiveTaxRateDto(rate) } }
            .toMap()

    @TransactionalOnOrganizationSchema(readOnly = true)
    fun findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date: LocalDate): Set<UUID> =
        taxRateRepository.findOrgTaxTypeCategoryIdsWithCurrentOrFutureRate(date).toSet()

    fun create(dto: TaxRateInsertDto): TaxRateResponseDto {
        val orgTaxTypeCategoryId = taxRateValidator.validateForCreate(dto)
        val savedDto = taxRateCache.create(dto, orgTaxTypeCategoryId)
        return toResponseDto(savedDto)
    }

    fun update(dto: TaxRateUpdateDto): TaxRateResponseDto {
        if (dto.name == null && dto.endDate == null) throw LibertyGenericException("Nothing to update")
        val existing = taxRateCache.getAll().firstOrNull { it.id == dto.id } ?: throw UpdatingNonExistingRecordException()
        taxRateValidator.validateForUpdate(existing, dto)
        val updated = dto.applyTo(existing)
        if (updated.endDate != null && updated.endDate != existing.endDate) requireTaxCategoryStillCovered(existing, updated.endDate)
        val savedDto = taxRateCache.save(updated)
        return toResponseDto(savedDto)
    }

    // Ending the last rate of a category leaves anything still pointing at that category without a rate.
    private fun requireTaxCategoryStillCovered(existing: TaxRateDto, newEndDate: LocalDate) {
        val orgTaxTypeCategoryId = existing.orgTaxTypeCategoryId ?: return
        val anotherRateCoversTheDayAfter = taxRateCache.getAll().any {
            it.id != existing.id &&
                it.orgTaxTypeCategoryId == orgTaxTypeCategoryId &&
                (it.endDate == null || it.endDate.isAfter(newEndDate))
        }
        if (anotherRateCoversTheDayAfter) return
        val blockingReferences = taxCategoryReferences.summarize(
            listOf(orgTaxTypeCategoryId),
            newEndDate.plusDays(1),
            setOf(TaxCategoryReferenceKind.DEFAULT, TaxCategoryReferenceKind.OVERRIDE)
        )[orgTaxTypeCategoryId].orEmpty()
        if (blockingReferences.isEmpty()) return
        val taxCategory = orgTaxTypeCategoryFetcher.getTaxCategoryById().getValue(orgTaxTypeCategoryId)
        val jurisdictionTaxTypeId = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .first { it.id == existing.orgJurisdictionTaxTypeId }.jurisdictionTaxTypeId
        val taxTypeLabel = jurisdictionTaxTypeFetcher.buildIndex().getValue(jurisdictionTaxTypeId).label
        throw LibertyGenericException(TaxCategoryMessages.rateEndRefused(taxCategory, taxTypeLabel, blockingReferences))
    }

    private fun toActiveTaxRateDto(rate: TaxRateEntity) = ActiveTaxRateDto(
        ratePercentage = rate.ratePercentage,
        rateFlatAmount = rate.rateFlatAmount
    )

    private fun toResponseDto(taxRateDto: TaxRateDto): TaxRateResponseDto {
        val platformIndex = jurisdictionTaxTypeFetcher.buildIndex()
        val parent = orgJurisdictionTaxTypeFetcher.getAllDtos().firstOrNull { it.id == taxRateDto.orgJurisdictionTaxTypeId }
        val taxLabel = parent?.let { platformIndex[it.jurisdictionTaxTypeId]?.label }
        val parentIsActive = parent?.status == OrgJurisdictionTaxTypeStatus.ACTIVE
        val taxCategoryById = orgTaxTypeCategoryFetcher.getTaxCategoryById()
        val taxCategory = taxRateDto.orgTaxTypeCategoryId?.let { taxCategoryById.getValue(it) }
        return taxRateMapper.toResponseDto(taxRateDto, taxCategory, taxLabel, parentIsActive)
    }
}
