package app.myliberty.easy_records.organizations.business.core.tax_rate

import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

// Reads the rows inside the caller's transaction instead of the cached list, so a caller holding the tax type lock
// sees what the previous lock holder committed.
@Component
class TaxRateLookup(
    private val taxRateRepository: TaxRateRepository,
    private val taxRateMapper: TaxRateMapper
) {

    fun findOrgJurisdictionTaxTypeId(taxRateId: UUID): UUID? =
        taxRateRepository.findOrgJurisdictionTaxTypeIdByTaxRateId(taxRateId)

    fun findById(taxRateId: UUID): TaxRateDto? =
        taxRateRepository.findById(taxRateId).map { taxRateMapper.toDomainDto(it) }.orElse(null)

    fun loadRatesOf(orgJurisdictionTaxTypeId: UUID): TaxTypeRates =
        TaxTypeRates(
            taxRateRepository.findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId)
                .map { taxRateMapper.toDomainDto(it) }
        )

    fun hasRateInForceOn(orgTaxTypeCategoryId: UUID, date: LocalDate, excludedRateId: UUID): Boolean =
        taxRateRepository.existsRateInForceOn(orgTaxTypeCategoryId, date, excludedRateId)
}
