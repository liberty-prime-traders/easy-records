package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.cache.CacheSchemaLevel
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.util.enums.SchemaLevel
import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@CacheSchemaLevel(SchemaLevel.ORGANIZATION)
@CacheConfig(cacheNames = [CacheNames.TAX_RATE])
class TaxRateCache(
    private val taxRateRepository: TaxRateRepository,
    private val taxRateMapper: TaxRateMapper
) {

    @Cacheable
    fun getAll(): Collection<TaxRateDto> = taxRateRepository.findAll().map { taxRateMapper.toDomainDto(it) }

    @CacheEvict(allEntries = true)
    fun create(insertDto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?): TaxRateDto {
        val entity = taxRateMapper.toEntity(insertDto, orgTaxTypeCategoryId)
        return taxRateMapper.toDomainDto(taxRateRepository.save(entity))
    }

    @CacheEvict(allEntries = true)
    fun save(taxRateDto: TaxRateDto): TaxRateDto {
        val saved = taxRateRepository.save(taxRateMapper.toEntity(taxRateDto))
        return taxRateMapper.toDomainDto(saved)
    }
}
