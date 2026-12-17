package app.myliberty.easy_records.platform.business.jurisdiction.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionCache
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionMapper
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionMappingContext
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeService
import org.springframework.stereotype.Service

@Service
@TransactionalOnPlatformSchema
class JurisdictionService(
    private val jurisdictionMapper: JurisdictionMapper,
    private val jurisdictionCache: JurisdictionCache,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val jurisdictionTypeService: JurisdictionTypeService
) {

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAll(): Collection<JurisdictionResponseDto> {
        val ctx = buildMappingContext()
        return jurisdictionCache.getAll().map { jurisdictionMapper.toResponseDto(it, ctx) }
    }

    private fun buildMappingContext() = JurisdictionMappingContext(
        typeNames = jurisdictionTypeService.getAll().associate { it.id to it.name },
        jurisdictionNames = jurisdictionCache.getAll().associate { it.id to it.name },
        taxTypesByJurisdiction = jurisdictionTaxTypeFetcher.getActiveTaxTypeIdsByJurisdiction()
    )
}
