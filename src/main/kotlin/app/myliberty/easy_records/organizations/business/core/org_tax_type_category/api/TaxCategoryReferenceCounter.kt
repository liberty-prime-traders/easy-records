package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import java.time.LocalDate
import java.util.UUID

// Overrides are counted by each product folder's ItemTaxCategoryLookup, not by an implementation of this interface.
interface TaxCategoryReferenceCounter {

    val referenceKind: TaxCategoryReferenceKind

    fun countCurrentOrFutureReferences(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long>
}
