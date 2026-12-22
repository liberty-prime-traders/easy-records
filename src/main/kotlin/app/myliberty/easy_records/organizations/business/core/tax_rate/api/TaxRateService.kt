package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.lock.api.OrgEntityAdvisoryLock
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeActiveGuard
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCategoryScope
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateLookup
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateValidator
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class TaxRateService(
    private val taxRateMapper: TaxRateMapper,
    private val taxRateCache: TaxRateCache,
    private val taxRateValidator: TaxRateValidator,
    private val taxRateLookup: TaxRateLookup,
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val orgJurisdictionTaxTypeActiveGuard: OrgJurisdictionTaxTypeActiveGuard,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val orgTaxTypeCategoryFetcher: OrgTaxTypeCategoryFetcher,
    private val orgEntityAdvisoryLock: OrgEntityAdvisoryLock
) {

    fun create(taxRateInsertDto: TaxRateInsertDto): TaxRateResponseDto {
        orgJurisdictionTaxTypeActiveGuard.requireActive(taxRateInsertDto.orgJurisdictionTaxTypeId)
        acquireTaxTypeLock(taxRateInsertDto.orgJurisdictionTaxTypeId)
        val taxRateCategoryScope = resolveTaxRateCategoryScope(taxRateInsertDto)
        val taxTypeRates = taxRateLookup.loadRatesOf(taxRateInsertDto.orgJurisdictionTaxTypeId)
        val openRateToClose = taxTypeRates.findOpenRate(
            taxRateCategoryScope.orgTaxTypeCategoryId,
            taxRateInsertDto.startDate
        )
        taxRateValidator.validateForCreate(taxRateInsertDto, taxRateCategoryScope, openRateToClose, taxTypeRates)
        if (openRateToClose != null)
            taxRateCache.save(openRateToClose.copy(endDate = taxRateInsertDto.startDate.minusDays(1)))
        val savedDto = taxRateCache.create(
            taxRateInsertDto.copy(name = StringUtils.normalize(taxRateInsertDto.name)),
            taxRateCategoryScope.orgTaxTypeCategoryId
        )
        val newRateEndDate = taxRateInsertDto.endDate
        if (openRateToClose != null && newRateEndDate != null)
            taxRateCache.createOpenEndedCopy(openRateToClose, newRateEndDate.plusDays(1))
        return toResponseDto(savedDto)
    }

    fun update(taxRateUpdateDto: TaxRateUpdateDto): TaxRateResponseDto {
        if (taxRateUpdateDto.name == null && taxRateUpdateDto.endDate == null)
            throw LibertyGenericException("Nothing has changed. Change the name or the end date, then save again.")
        val orgJurisdictionTaxTypeId = taxRateLookup.findOrgJurisdictionTaxTypeId(taxRateUpdateDto.id)
            ?: throw UpdatingNonExistingRecordException()
        orgJurisdictionTaxTypeActiveGuard.requireActive(orgJurisdictionTaxTypeId)
        acquireTaxTypeLock(orgJurisdictionTaxTypeId)
        val existing = taxRateLookup.findById(taxRateUpdateDto.id)
            ?: throw UpdatingNonExistingRecordException()
        taxRateValidator.validateForUpdate(existing, taxRateUpdateDto)
        val updated = taxRateUpdateDto.applyTo(existing)
        val savedDto = taxRateCache.save(updated)
        return toResponseDto(savedDto)
    }

    // Shares the default-category lock so ending a rate and changing the default never interleave.
    private fun acquireTaxTypeLock(orgJurisdictionTaxTypeId: UUID) {
        orgEntityAdvisoryLock.acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
    }

    private fun resolveTaxRateCategoryScope(taxRateInsertDto: TaxRateInsertDto): TaxRateCategoryScope {
        val parent = orgJurisdictionTaxTypeFetcher.getDto(taxRateInsertDto.orgJurisdictionTaxTypeId)
        val taxApplicationLevel = jurisdictionTaxTypeFetcher.getTaxApplicationLevel(parent.jurisdictionTaxTypeId)
        if (taxApplicationLevel == TaxApplicationLevel.TRANSACTION) {
            if (taxRateInsertDto.taxCategory != null)
                throw LibertyGenericException(
                    "This tax covers the whole sale, so it has no tax category. Leave it empty."
                )
            return TaxRateCategoryScope.WholeTransaction
        }
        val taxCategory = taxRateInsertDto.taxCategory ?: TaxCategory.STANDARD
        if (!taxCategory.carriesRate)
            throw LibertyGenericException("${taxCategory.label} sales carry no tax rate. Choose Standard or Reduced.")
        return TaxRateCategoryScope.CategoryRow(
            orgTaxTypeCategoryFetcher.requireOpenCategoryId(taxRateInsertDto.orgJurisdictionTaxTypeId, taxCategory)
        )
    }

    private fun toResponseDto(taxRateDto: TaxRateDto): TaxRateResponseDto {
        val platformIndex = jurisdictionTaxTypeFetcher.buildIndex()
        val parent = orgJurisdictionTaxTypeFetcher.findDto(taxRateDto.orgJurisdictionTaxTypeId)
        val taxLabel = parent?.let { platformIndex[it.jurisdictionTaxTypeId]?.label }
        val parentIsActive = parent?.status == OrgJurisdictionTaxTypeStatus.ACTIVE
        val taxCategory = taxRateDto.orgTaxTypeCategoryId?.let {
            orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOf(it)).getValue(it)
        }
        return taxRateMapper.toResponseDto(taxRateDto, taxCategory, taxLabel, parentIsActive)
    }
}
