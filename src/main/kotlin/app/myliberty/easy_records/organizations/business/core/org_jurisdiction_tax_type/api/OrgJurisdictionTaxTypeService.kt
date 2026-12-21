package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.organizations.business.core.account.api.AccountService
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.OrgJurisdictionTaxTypeCache
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.TaxAccountsValidator
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeInitialDefault
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema
class OrgJurisdictionTaxTypeService(
    private val orgJurisdictionTaxTypeCache: OrgJurisdictionTaxTypeCache,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxAccountsValidator: TaxAccountsValidator,
    private val accountService: AccountService,
    private val orgTaxTypeDefaultCategoryService: OrgTaxTypeDefaultCategoryService,
    private val orgTaxTypeCategoryService: OrgTaxTypeCategoryService
) {

    fun getAll(): List<OrgJurisdictionTaxTypeResponseDto> {
        val index = jurisdictionTaxTypeFetcher.buildIndex()
        val accountNamesByCode = accountService.getAccountNamesByCode()
        return orgJurisdictionTaxTypeCache.getAll().map { toResponseDto(it, index, accountNamesByCode) }
    }

    fun createAll(insertDtos: List<OrgJurisdictionTaxTypeInsertDto>): List<OrgJurisdictionTaxTypeResponseDto> {
        val index = jurisdictionTaxTypeFetcher.buildIndex()
        validateAll(insertDtos, index)
        val defaultTaxCategoryByJurisdictionTaxTypeId = insertDtos
            .mapNotNull { dto -> dto.defaultTaxCategory?.let { dto.jurisdictionTaxTypeId to it } }
            .toMap()
        val savedDtos = orgJurisdictionTaxTypeCache.createAll(insertDtos)
        createCategoriesAndDefaults(
            savedDtos.filter { it.jurisdictionTaxTypeId in defaultTaxCategoryByJurisdictionTaxTypeId },
            defaultTaxCategoryByJurisdictionTaxTypeId,
            index
        )
        val accountNamesByCode = accountService.getAccountNamesByCode()
        return savedDtos.map { toResponseDto(it, index, accountNamesByCode) }
    }

    private fun createCategoriesAndDefaults(
        savedDtos: List<OrgJurisdictionTaxTypeDto>,
        defaultTaxCategoryByJurisdictionTaxTypeId: Map<UUID, TaxCategory>,
        platformTaxTypeDtoById: Map<UUID, PlatformTaxTypeDto>
    ) {
        val startDate = DateTimes.Local.Now.organization()
        savedDtos.forEach { savedDto ->
            orgTaxTypeCategoryService.createCategories(
                savedDto.id,
                platformTaxTypeDtoById.getValue(savedDto.jurisdictionTaxTypeId).supportedTaxCategories,
                startDate
            )
        }
        orgTaxTypeDefaultCategoryService.createInitialRows(
            savedDtos.map { savedDto ->
                OrgTaxTypeInitialDefault(
                    orgJurisdictionTaxTypeId = savedDto.id,
                    taxCategory = defaultTaxCategoryByJurisdictionTaxTypeId.getValue(savedDto.jurisdictionTaxTypeId),
                    startDate = startDate
                )
            }
        )
    }

    fun update(dto: OrgJurisdictionTaxTypeUpdateDto): OrgJurisdictionTaxTypeResponseDto {
        val existing = orgJurisdictionTaxTypeCache.getAll().find { it.id == dto.id }
            ?: throw UpdatingNonExistingRecordException()
        val index = jurisdictionTaxTypeFetcher.buildIndex()
        val platformTaxType = index[existing.jurisdictionTaxTypeId] ?: throw LibertyGenericException("Jurisdiction tax type not found")
        val updated = dto.applyTo(existing).let {
            if (platformTaxType.taxRecoveryType != TaxRecoveryType.RECOVERABLE) {
                it.copy(recoverableAccountCode = null)
            } else it
        }
        taxAccountsValidator.validate(updated.payableAccountCode, updated.recoverableAccountCode, platformTaxType)
        orgJurisdictionTaxTypeCache.saveAll(listOf(updated))
        val accountNamesByCode = accountService.getAccountNamesByCode()
        return toResponseDto(updated, index, accountNamesByCode)
    }

    private fun validateAll(
        orgJurisdictionTaxTypeInsertDtos: List<OrgJurisdictionTaxTypeInsertDto>,
        platformTaxTypeDtoById: Map<UUID, PlatformTaxTypeDto>
    ) {
        val activeIds = jurisdictionTaxTypeFetcher.getActiveIds()
        val existingJurisdictionIds = orgJurisdictionTaxTypeCache.getAll().mapTo(HashSet()) { it.jurisdictionTaxTypeId }
        val seen = HashSet<UUID>()
        orgJurisdictionTaxTypeInsertDtos.forEach { insertDto ->
            val platformTaxType = platformTaxTypeDtoById[insertDto.jurisdictionTaxTypeId] ?: throw LibertyGenericException("Jurisdiction tax type not found: ${insertDto.jurisdictionTaxTypeId}")
            val taxLabel = platformTaxType.label
            if (!seen.add(insertDto.jurisdictionTaxTypeId))
                throw LibertyGenericException("Duplicate jurisdiction tax type in request: $taxLabel")
            if (insertDto.jurisdictionTaxTypeId !in activeIds)
                throw LibertyGenericException("Jurisdiction tax type not found or is already stopped: $taxLabel")
            if (insertDto.jurisdictionTaxTypeId in existingJurisdictionIds)
                throw LibertyGenericException("$taxLabel is already registered for this organization")
            if (platformTaxType.appliesToWholeTransaction()) {
                if (insertDto.defaultTaxCategory != null)
                    throw LibertyGenericException("$taxLabel applies to the whole transaction, so it has no default tax category")
            } else {
                val defaultTaxCategory = insertDto.defaultTaxCategory
                    ?: throw LibertyGenericException("$taxLabel needs a default tax category")
                if (defaultTaxCategory !in platformTaxType.supportedTaxCategories)
                    throw LibertyGenericException("$taxLabel does not support the ${defaultTaxCategory.label} tax category")
            }
            taxAccountsValidator.validate(insertDto.payableAccountCode, insertDto.recoverableAccountCode, platformTaxType)
        }
    }

    private fun toResponseDto(
        dto: OrgJurisdictionTaxTypeDto,
        taxTypeById: Map<UUID, PlatformTaxTypeDto>,
        accountNamesByCode: Map<String, String>
    ): OrgJurisdictionTaxTypeResponseDto {
        val platformTaxType = taxTypeById[dto.jurisdictionTaxTypeId] ?: throw LibertyGenericException("Jurisdiction tax type not found")
        return OrgJurisdictionTaxTypeResponseDto(
            id = dto.id,
            referenceNumber = dto.referenceNumber,
            createdOn = dto.createdOn,
            status = dto.status,
            jurisdictionTaxTypeId = dto.jurisdictionTaxTypeId,
            platformTaxId = platformTaxType.id,
            taxLabel = platformTaxType.label,
            taxRecoveryType = platformTaxType.taxRecoveryType,
            payableAccountCode = dto.payableAccountCode,
            payableAccount = accountNamesByCode[dto.payableAccountCode],
            recoverableAccountCode = dto.recoverableAccountCode,
            recoverableAccount = accountNamesByCode[dto.recoverableAccountCode],
            taxApplicationLevel = platformTaxType.taxApplicationLevel,
            supportedTaxCategories = platformTaxType.supportedTaxCategories,
        )
    }
}
