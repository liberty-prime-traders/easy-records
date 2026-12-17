package app.myliberty.easy_records.platform.business.jurisdiction_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.jurisdiction_type.JurisdictionTypeRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema(readOnly = true)
class JurisdictionTypeFetcher(private val jurisdictionTypeRepository: JurisdictionTypeRepository) {

    // Reads the table, not the cache: the seeders write through repositories and a cached list would miss their rows.
    fun getIdsByCode(): Map<String, UUID> =
        jurisdictionTypeRepository.findAll().associate { it.code to checkNotNull(it.id) }
}
