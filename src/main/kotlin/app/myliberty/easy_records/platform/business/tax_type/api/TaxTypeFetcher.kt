package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeCache
import app.myliberty.easy_records.platform.business.tax_type.TaxTypeRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnPlatformSchema(readOnly = true)
class TaxTypeFetcher(
    private val taxTypeCache: TaxTypeCache,
    private val taxTypeRepository: TaxTypeRepository
) {
    fun getAllDtos(): Collection<TaxTypeDto> = taxTypeCache.getAll()

    // Reads the table, not the cache: the seeders write through repositories and a cached list would miss their rows.
    fun getIdsByCode(): Map<TaxTypeCode, UUID> =
        taxTypeRepository.findAll().associate { entity -> entity.code to checkNotNull(entity.id) }
}
