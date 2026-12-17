package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.cache.CacheSchemaLevel
import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDto
import app.myliberty.easy_records.util.enums.SchemaLevel
import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Component

@Component
@CacheSchemaLevel(SchemaLevel.PLATFORM)
@CacheConfig(cacheNames = [CacheNames.JURISDICTION])
class JurisdictionCache(
    private val jurisdictionRepository: JurisdictionRepository,
    private val mapper: JurisdictionMapper
) {

    @Cacheable
    fun getAll(): Collection<JurisdictionDto> = jurisdictionRepository.findAll().map { mapper.toDomainDto(it) }
}
