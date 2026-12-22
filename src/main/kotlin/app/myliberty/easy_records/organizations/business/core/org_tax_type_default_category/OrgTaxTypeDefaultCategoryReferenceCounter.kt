package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceCounter
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceKind
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

@Component
class OrgTaxTypeDefaultCategoryReferenceCounter(
    private val orgTaxTypeDefaultCategoryRepository: OrgTaxTypeDefaultCategoryRepository
) : TaxCategoryReferenceCounter {

    override val referenceKind = TaxCategoryReferenceKind.DEFAULT

    override fun countCurrentOrFutureReferences(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long> =
        orgTaxTypeDefaultCategoryRepository.countCurrentOrFutureByCategory(orgTaxTypeCategoryIds, asOfDate)
            .associate { it.orgTaxTypeCategoryId to it.referenceCount }
}
