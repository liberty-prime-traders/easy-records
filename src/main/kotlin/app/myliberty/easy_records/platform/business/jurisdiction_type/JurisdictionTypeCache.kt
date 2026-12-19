package app.myliberty.easy_records.platform.business.jurisdiction_type

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.cache.CacheSchemaLevel
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeDto
import app.myliberty.easy_records.util.enums.SchemaLevel
import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Component

@Component
@CacheSchemaLevel(SchemaLevel.PLATFORM)
@CacheConfig(cacheNames = [CacheNames.JURISDICTION_TYPE])
class JurisdictionTypeCache(
    private val jurisdictionTypeRepository: JurisdictionTypeRepository,
    private val mapper: JurisdictionTypeMapper
) {

    @Cacheable
    fun getAll(): Collection<JurisdictionTypeDto> = jurisdictionTypeRepository.findAll().map { mapper.toDomainDto(it) }
}
