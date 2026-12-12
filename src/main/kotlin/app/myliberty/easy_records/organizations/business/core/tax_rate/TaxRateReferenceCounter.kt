package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceCounter
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

@Component
class TaxRateReferenceCounter(private val taxRateRepository: TaxRateRepository) : TaxCategoryReferenceCounter {

    override val referenceKind = TaxCategoryReferenceKind.RATE

    override fun countCurrentOrFutureReferences(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long> =
        taxRateRepository.findAllByOrgTaxTypeCategoryIdIn(orgTaxTypeCategoryIds)
            .filter { it.endDate == null || !it.endDate!!.isBefore(asOfDate) }
            .groupingBy { requireNotNull(it.orgTaxTypeCategoryId) }
            .eachCount()
            .mapValues { it.value.toLong() }
}
