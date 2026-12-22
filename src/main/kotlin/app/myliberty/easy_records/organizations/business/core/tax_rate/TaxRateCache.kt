package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.configuration.cache.CacheNames
import app.myliberty.easy_records.configuration.cache.CacheSchemaLevel
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.util.enums.SchemaLevel
import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Component
import java.time.LocalDate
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
    fun create(taxRateInsertDto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?): TaxRateDto {
        val saved = taxRateRepository.save(taxRateMapper.toEntity(taxRateInsertDto, orgTaxTypeCategoryId))
        return taxRateMapper.toDomainDto(saved)
    }

    // Flushes at once: Hibernate runs inserts first, so the closed rate must reach the open-name index before its copy.
    @CacheEvict(allEntries = true)
    fun save(taxRateDto: TaxRateDto): TaxRateDto {
        val saved = taxRateRepository.saveAndFlush(taxRateMapper.toEntity(taxRateDto))
        return taxRateMapper.toDomainDto(saved)
    }

    @CacheEvict(allEntries = true)
    fun createOpenEndedCopy(replacedRate: TaxRateDto, startDate: LocalDate): TaxRateDto {
        val saved = taxRateRepository.save(
            TaxRateEntity(
                orgJurisdictionTaxTypeId = replacedRate.orgJurisdictionTaxTypeId,
                orgTaxTypeCategoryId = replacedRate.orgTaxTypeCategoryId,
                name = replacedRate.name,
                ratePercentage = replacedRate.ratePercentage,
                rateFlatAmount = replacedRate.rateFlatAmount,
                taxIsBilledToCustomerSeparately = replacedRate.taxIsBilledToCustomerSeparately,
                taxIsIncludedInTaxableAmount = replacedRate.taxIsIncludedInTaxableAmount,
                startDate = startDate
            )
        )
        return taxRateMapper.toDomainDto(saved)
    }
}
