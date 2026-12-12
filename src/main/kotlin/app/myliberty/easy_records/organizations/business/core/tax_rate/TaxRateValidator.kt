package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateUpdateDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@Component
class TaxRateValidator(
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxRateCache: TaxRateCache,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher
) {

    // Returns the category row the rate belongs to; null exactly when the tax type applies to the whole transaction.
    fun validateForCreate(dto: TaxRateInsertDto): UUID? {
        validateName(dto.name)
        validateDates(dto.startDate, dto.endDate)
        val parent = orgJurisdictionTaxTypeFetcher.getAllDtos()
            .firstOrNull { it.id == dto.orgJurisdictionTaxTypeId }
            ?: throw LibertyGenericException("Org jurisdiction tax type not found")
        if (parent.status != OrgJurisdictionTaxTypeStatus.ACTIVE)
            throw LibertyGenericException("Cannot create a rate for an inactive Tax Type")
        val taxApplicationLevel = jurisdictionTaxTypeFetcher.getTaxApplicationLevel(parent.jurisdictionTaxTypeId)
        val orgTaxTypeCategoryId = resolveOrgTaxTypeCategoryId(dto, taxApplicationLevel)
        validateRateValue(parent.jurisdictionTaxTypeId, dto.ratePercentage, dto.rateFlatAmount?.toBigDecimal())
        val overlappingRates = overlappingRates(
            dto.orgJurisdictionTaxTypeId,
            orgTaxTypeCategoryId,
            dto.startDate,
            dto.endDate
        )
        val conflictingRate = when (taxApplicationLevel) {
            TaxApplicationLevel.LINE_ITEM -> overlappingRates.firstOrNull { StringUtils.isEquivalent(it.name, dto.name) }
            TaxApplicationLevel.TRANSACTION -> overlappingRates.firstOrNull()
        }
        conflictingRate?.let { throwOverlapError(it) }
        return orgTaxTypeCategoryId
    }

    fun validateForUpdate(taxRateDto: TaxRateDto, dto: TaxRateUpdateDto) {
        val id = taxRateDto.id
        val updatedName = dto.name?.orElseThrow { LibertyGenericException("Name must not be null") }
            ?.also { validateName(it) }
        val updatedEndDate = dto.endDate?.orElseThrow { LibertyGenericException("End date must not be null") }
            ?.also { validateDates(taxRateDto.startDate, it) }
        if (updatedName == null && updatedEndDate == null) return
        val effectiveName = updatedName ?: taxRateDto.name
        val effectiveEndDate = updatedEndDate ?: taxRateDto.endDate
        val taxApplicationLevel = getTaxApplicationLevel(taxRateDto.orgJurisdictionTaxTypeId)
        val candidates = overlappingRates(
            taxRateDto.orgJurisdictionTaxTypeId,
            taxRateDto.orgTaxTypeCategoryId,
            taxRateDto.startDate,
            effectiveEndDate,
            excludeId = id
        )
        val conflict = when (taxApplicationLevel) {
            TaxApplicationLevel.LINE_ITEM -> candidates.firstOrNull { StringUtils.isEquivalent(it.name, effectiveName) }
            TaxApplicationLevel.TRANSACTION -> candidates.firstOrNull()
        }
        conflict?.let { throwOverlapError(it) }
    }

    private fun resolveOrgTaxTypeCategoryId(dto: TaxRateInsertDto, taxApplicationLevel: TaxApplicationLevel): UUID? {
        if (taxApplicationLevel == TaxApplicationLevel.TRANSACTION) {
            if (dto.taxCategory != null)
                throw LibertyGenericException("This tax type applies to the whole transaction, so it takes no tax category")
            return null
        }
        val taxCategory = dto.taxCategory ?: TaxCategory.STANDARD
        if (!taxCategory.carriesRate)
            throw LibertyGenericException("Only the Standard and Reduced tax categories carry rates")
        return orgTaxTypeCategoryFetcher.requireOpenCategoryId(dto.orgJurisdictionTaxTypeId, taxCategory)
    }

    private fun validateName(name: String) {
        StringUtils.requireHasValue(name, "Name must not be blank")
    }

    private fun validateDates(startDate: LocalDate, endDate: LocalDate?) {
        if (endDate != null && endDate.isBefore(DateTimes.Local.Now.organization()))
            throw LibertyGenericException("End date must not be in the past")
        if (endDate != null && startDate.isAfter(endDate))
            throw LibertyGenericException("The start date must be before the end date")
    }

    private fun overlappingRates(
        orgJurisdictionTaxTypeId: UUID,
        orgTaxTypeCategoryId: UUID?,
        startDate: LocalDate,
        endDate: LocalDate?,
        excludeId: UUID? = null
    ): List<TaxRateDto> =
        taxRateCache.getAll().filter {
            it.orgJurisdictionTaxTypeId == orgJurisdictionTaxTypeId &&
            it.orgTaxTypeCategoryId == orgTaxTypeCategoryId &&
            (excludeId == null || it.id != excludeId) &&
            (endDate == null || !it.startDate.isAfter(endDate)) &&
            (it.endDate == null || !it.endDate.isBefore(startDate))
        }

    private fun getTaxApplicationLevel(orgJurisdictionTaxTypeId: UUID): TaxApplicationLevel {
        val parent = orgJurisdictionTaxTypeFetcher.getAllDtos().first { it.id == orgJurisdictionTaxTypeId }
        return jurisdictionTaxTypeFetcher.getTaxApplicationLevel(parent.jurisdictionTaxTypeId)
    }

    private fun throwOverlapError(conflict: TaxRateDto) {
        val expiry = if (conflict.endDate != null) "expires on ${conflict.endDate}" else "never expires"
        throw LibertyGenericException("'${conflict.name}' starts on ${conflict.startDate} and $expiry. Please adjust your dates to avoid this overlap.")
    }

    private fun validateRateValue(
        jurisdictionTaxTypeId: UUID,
        ratePercentage: BigDecimal?,
        rateFlatAmount: BigDecimal?
    ) {
        when (jurisdictionTaxTypeFetcher.getCalculationMethod(jurisdictionTaxTypeId)) {
            TaxCalculationMethod.PERCENTAGE -> {
                if (ratePercentage == null)
                    throw LibertyGenericException("ratePercentage is required for PERCENTAGE tax types")
                if (ratePercentage < BigDecimal.ZERO)
                    throw LibertyGenericException("ratePercentage must be not be negative")
                if (ratePercentage > BigDecimal.valueOf(100))
                    throw LibertyGenericException("ratePercentage must not exceed 100")
                if (rateFlatAmount != null)
                    throw LibertyGenericException("rateFlatAmount must not be provided for PERCENTAGE tax types")
            }
            TaxCalculationMethod.FIXED_VALUE -> {
                if (rateFlatAmount == null)
                    throw LibertyGenericException("rateFlatAmount is required for FIXED_VALUE tax types")
                if (ratePercentage != null)
                    throw LibertyGenericException("ratePercentage must not be provided for FIXED_VALUE tax types")
            }
        }
    }

}
