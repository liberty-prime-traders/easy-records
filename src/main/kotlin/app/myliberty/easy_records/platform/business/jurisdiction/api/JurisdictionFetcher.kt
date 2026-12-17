package app.myliberty.easy_records.platform.business.jurisdiction.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionCache
import app.myliberty.easy_records.platform.business.jurisdiction.JurisdictionRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema(readOnly = true)
class JurisdictionFetcher(
    private val jurisdictionCache: JurisdictionCache,
    private val jurisdictionRepository: JurisdictionRepository
) {
    fun getAllDtos(): Collection<JurisdictionDto> = jurisdictionCache.getAll()

    // Reads the table, not the cache: the seeders write through repositories and a cached list would miss their rows.
    fun getIdsByCode(): Map<String, UUID> = jurisdictionRepository.findAll().associate { it.code to checkNotNull(it.id) }
}
