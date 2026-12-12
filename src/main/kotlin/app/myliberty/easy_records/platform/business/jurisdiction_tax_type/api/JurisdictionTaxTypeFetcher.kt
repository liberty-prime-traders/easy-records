package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.JurisdictionTaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema(readOnly = true)
class JurisdictionTaxTypeFetcher(
    private val jurisdictionTaxTypeCache: JurisdictionTaxTypeCache,
    private val jurisdictionFetcher: JurisdictionFetcher,
    private val taxTypeFetcher: TaxTypeFetcher
) {

    fun getCalculationMethod(jurisdictionTaxTypeId: UUID): TaxCalculationMethod {
        return getTaxType(jurisdictionTaxTypeId).calculationMethod
    }

    fun getTaxApplicationLevel(jurisdictionTaxTypeId: UUID): TaxApplicationLevel {
        return getTaxType(jurisdictionTaxTypeId).taxApplicationLevel
    }

    fun getSupportedTaxCategories(jurisdictionTaxTypeId: UUID): Set<TaxCategory> =
        getTaxType(jurisdictionTaxTypeId).supportedTaxCategories

    fun requireSupportedTaxCategory(jurisdictionTaxTypeId: UUID, taxCategory: TaxCategory) {
        val taxType = getTaxType(jurisdictionTaxTypeId)
        if (taxCategory !in taxType.supportedTaxCategories)
            throw LibertyGenericException("${taxType.name} does not support the ${taxCategory.name} tax category")
    }

    fun getTaxType(jurisdictionTaxTypeId: UUID): TaxTypeDto {
        val link = getLink(jurisdictionTaxTypeId)
        return taxTypeFetcher.getAllDtos().find { it.id == link.taxTypeId }
            ?: throw LibertyGenericException("Tax type not found for jurisdiction link")
    }

    fun getNames(jurisdictionTaxTypeIds: Collection<UUID>): Map<UUID, JurisdictionTaxTypeNames> {
        if (jurisdictionTaxTypeIds.isEmpty()) return emptyMap()
        val idSet = jurisdictionTaxTypeIds.toSet()
        val jurisdictionIndex = jurisdictionFetcher.getAllDtos().associateBy { it.id }
        val taxTypeIndex = taxTypeFetcher.getAllDtos().associateBy { it.id }
        return jurisdictionTaxTypeCache.getAll()
            .filter { it.id in idSet }
            .associate { link ->
                val jurisdictionName = jurisdictionIndex[link.jurisdictionId]?.name
                    ?: throw LibertyGenericException("Jurisdiction not found for jurisdiction link")
                val taxTypeName = taxTypeIndex[link.taxTypeId]?.name
                    ?: throw LibertyGenericException("Tax type not found for jurisdiction link")
                link.id to JurisdictionTaxTypeNames(jurisdictionName, taxTypeName)
            }
    }

    private fun getLink(jurisdictionTaxTypeId: UUID): JurisdictionTaxTypeDto {
        return jurisdictionTaxTypeCache.getAll().find { it.id == jurisdictionTaxTypeId }
            ?: throw LibertyGenericException("Jurisdiction tax type not found for link id: $jurisdictionTaxTypeId")
    }

    fun getIdsByTaxTypeId(taxTypeId: UUID): Set<UUID> =
        jurisdictionTaxTypeCache.getAll().filter { it.taxTypeId == taxTypeId }.mapTo(HashSet()) { it.id }

    fun isInUse(taxTypeId: UUID): Boolean =
        jurisdictionTaxTypeCache.getAll().any { it.taxTypeId == taxTypeId }

    fun getActiveIds(): Set<UUID> =
        jurisdictionTaxTypeCache.getActive().map { it.id }.toHashSet()

    fun buildIndex(): Map<UUID, PlatformTaxTypeDto> {
        val jurisdictionIndex = jurisdictionFetcher.getAllDtos().associateBy { it.id }
        val taxTypeIndex = taxTypeFetcher.getAllDtos().associateBy { it.id }
        return jurisdictionTaxTypeCache.getAll().mapNotNull { link ->
            val jurisdiction = jurisdictionIndex[link.jurisdictionId] ?: return@mapNotNull null
            val taxType = taxTypeIndex[link.taxTypeId] ?: return@mapNotNull null
            link.id to PlatformTaxTypeDto(
                taxType.id,
                "${jurisdiction.name} - ${taxType.name}",
                taxType.taxRecoveryType,
                taxType.taxApplicationLevel,
                taxType.supportedTaxCategories
            )
        }.toMap()
    }

    fun getActiveTaxTypeIdsByJurisdiction(): Map<UUID, List<UUID>> =
        jurisdictionTaxTypeCache.getAll()
            .filter { it.active }
            .groupBy { it.jurisdictionId }
            .mapValues { (_, dtos) -> dtos.map { it.taxTypeId } }
}
