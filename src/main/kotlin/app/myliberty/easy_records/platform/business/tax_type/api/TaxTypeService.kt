package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.TaxApplicationLevelLock
import app.myliberty.easy_records.platform.business.tax_type.TaxCategorySetPropagator
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeMapper
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema
class TaxTypeService(
    private val taxTypeMapper: TaxTypeMapper,
    private val taxTypeCache: TaxTypeCache,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxCategorySetPropagator: TaxCategorySetPropagator,
    private val taxApplicationLevelLock: TaxApplicationLevelLock
) {

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAll(): Collection<TaxTypeResponseDto> =
        taxTypeCache.getAll().map { taxTypeMapper.toResponseDto(it) }

    fun create(dto: TaxTypeInsertDto): TaxTypeResponseDto {
        StringUtils.requireHasValue(dto.name, "Name must not be blank")
        requireSupportedTaxCategoriesMatchLevel(dto.taxApplicationLevel, dto.supportedTaxCategories)
        if (taxTypeCache.getAll().any { StringUtils.isEquivalent(it.name, dto.name) })
            throw LibertyGenericException("A tax type named '${dto.name}' already exists")
        val saved = taxTypeCache.create(dto)
        return taxTypeMapper.toResponseDto(saved)
    }

    fun update(dto: TaxTypeUpdateDto): TaxTypeResponseDto {
        val existing = taxTypeCache.getAll().find { it.id == dto.id }
            ?: throw UpdatingNonExistingRecordException()
        val effectiveName = dto.name?.orElse(existing.name) ?: existing.name
        StringUtils.requireHasValue(effectiveName, "Name must not be blank")
        val taxApplicationLevel = dto.taxApplicationLevel?.orElse(existing.taxApplicationLevel)
            ?: existing.taxApplicationLevel
        val taxApplicationLevelChanges = taxApplicationLevel != existing.taxApplicationLevel
        if (taxApplicationLevelChanges) taxApplicationLevelLock.requireNoOrgTaxTypes(existing.id, existing.name)
        val suppliedTaxCategories = dto.supportedTaxCategories?.orElse(null)
        val movesToTransactionLevel = taxApplicationLevel == TaxApplicationLevel.TRANSACTION
        val becomesTransactionLevel = taxApplicationLevelChanges && movesToTransactionLevel
        val changedTaxCategories = when {
            suppliedTaxCategories != null -> suppliedTaxCategories
            becomesTransactionLevel -> emptySet()
            else -> null
        }
        val effectiveTaxCategories = changedTaxCategories ?: existing.supportedTaxCategories
        requireSupportedTaxCategoriesMatchLevel(taxApplicationLevel, effectiveTaxCategories)
        if (changedTaxCategories != null) {
            val removedTaxCategories = existing.supportedTaxCategories - changedTaxCategories
            taxCategorySetPropagator.requireRemovable(existing.id, removedTaxCategories)
        }
        if (taxTypeCache.getAll().any { StringUtils.isEquivalent(it.name, effectiveName) && it.id != existing.id })
            throw LibertyGenericException("A tax type named '$effectiveName' already exists")
        val updated = dto.applyTo(existing).copy(supportedTaxCategories = effectiveTaxCategories)
        val saved = taxTypeCache.save(updated)
        if (changedTaxCategories != null)
            taxCategorySetPropagator.propagate(
                existing.id,
                changedTaxCategories - existing.supportedTaxCategories,
                existing.supportedTaxCategories - changedTaxCategories
            )
        return taxTypeMapper.toResponseDto(saved)
    }

    fun delete(id: UUID) {
        if (jurisdictionTaxTypeFetcher.isInUse(id))
            throw LibertyGenericException("Tax type is in use and cannot be deleted")
        taxTypeCache.delete(id)
    }

    private fun requireSupportedTaxCategoriesMatchLevel(
        taxApplicationLevel: TaxApplicationLevel,
        supportedTaxCategories: Set<TaxCategory>
    ) {
        if (taxApplicationLevel == TaxApplicationLevel.TRANSACTION) {
            if (supportedTaxCategories.isNotEmpty())
                throw LibertyGenericException("A transaction-level tax type does not use tax categories")
            return
        }
        if (supportedTaxCategories.isEmpty()) throw LibertyGenericException("At least one tax category is required")
    }
}
