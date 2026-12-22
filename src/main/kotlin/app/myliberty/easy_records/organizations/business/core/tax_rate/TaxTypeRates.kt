package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.util.business.StringUtils
import java.time.LocalDate
import java.util.UUID

// The rates of one org tax type as read once under its lock, so every rule of a create or update sees the same rows.
class TaxTypeRates(private val taxRateDtos: List<TaxRateDto>) {

    fun findOpenRate(orgTaxTypeCategoryId: UUID?, startedBefore: LocalDate): TaxRateDto? =
        taxRateDtos.firstOrNull { taxRateDto ->
            val inSameCategory = taxRateDto.orgTaxTypeCategoryId == orgTaxTypeCategoryId
            val hasNoEndDate = taxRateDto.endDate == null
            inSameCategory && hasNoEndDate && taxRateDto.startDate.isBefore(startedBefore)
        }

    fun findOpenRateWithName(name: String, excludedRateId: UUID?): TaxRateDto? =
        taxRateDtos.firstOrNull { taxRateDto ->
            val hasNoEndDate = taxRateDto.endDate == null
            val isExcluded = taxRateDto.id == excludedRateId
            hasNoEndDate && !isExcluded && StringUtils.isEquivalent(taxRateDto.name, name)
        }

    fun findOverlappingRates(
        orgTaxTypeCategoryId: UUID?,
        startDate: LocalDate,
        endDate: LocalDate?,
        excludedRateId: UUID?
    ): List<TaxRateDto> =
        taxRateDtos.filter { taxRateDto ->
            val inSameCategory = taxRateDto.orgTaxTypeCategoryId == orgTaxTypeCategoryId
            val isExcluded = taxRateDto.id == excludedRateId
            val startsBeforeNewEnd = endDate == null || !taxRateDto.startDate.isAfter(endDate)
            val endsAfterNewStart = taxRateDto.endDate == null || !taxRateDto.endDate.isBefore(startDate)
            inSameCategory && !isExcluded && startsBeforeNewEnd && endsAfterNewStart
        }
}
