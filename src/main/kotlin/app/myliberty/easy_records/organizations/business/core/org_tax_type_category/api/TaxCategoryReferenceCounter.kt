package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import java.time.LocalDate
import java.util.UUID

// Overrides are counted by each product folder's ItemTaxCategoryLookup, not by an implementation of this interface.
interface TaxCategoryReferenceCounter {

    val referenceKind: TaxCategoryReferenceKind

    // Counts references per category row that are current or future on asOfDate: no end date, or an end date on or after it.
    fun countCurrentOrFutureReferences(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long>
}
