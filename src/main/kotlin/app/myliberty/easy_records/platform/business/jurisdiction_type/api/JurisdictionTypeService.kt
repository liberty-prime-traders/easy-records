package app.myliberty.easy_records.platform.business.jurisdiction_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction_type.JurisdictionTypeCache
import app.myliberty.easy_records.platform.business.jurisdiction_type.JurisdictionTypeMapper
import org.springframework.stereotype.Service

@Service
@TransactionalOnPlatformSchema
class JurisdictionTypeService(
    private val jurisdictionTypeMapper: JurisdictionTypeMapper,
    private val jurisdictionTypeCache: JurisdictionTypeCache
) {

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAll(): Collection<JurisdictionTypeResponseDto> =
        jurisdictionTypeCache.getAll().map { jurisdictionTypeMapper.toResponseDto(it) }
}
