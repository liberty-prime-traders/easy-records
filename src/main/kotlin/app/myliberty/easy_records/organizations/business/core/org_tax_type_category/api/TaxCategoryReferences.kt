package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.ItemTaxCategoryLookup
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.util.UUID

// Counters and lookups are resolved lazily because the domains that implement them depend on this one.
@Component
class TaxCategoryReferences(
    private val taxCategoryReferenceCounters: ObjectProvider<TaxCategoryReferenceCounter>,
    private val itemTaxCategoryLookups: ObjectProvider<ItemTaxCategoryLookup>
) {

    fun summarize(
        orgTaxTypeCategoryIds: Collection<UUID>,
        asOfDate: LocalDate,
        referenceKinds: Set<TaxCategoryReferenceKind> = TaxCategoryReferenceKind.entries.toSet()
    ): Map<UUID, List<TaxCategoryReferenceSummary>> {
        if (orgTaxTypeCategoryIds.isEmpty()) return emptyMap()
        val summariesByCategoryId = HashMap<UUID, MutableList<TaxCategoryReferenceSummary>>()
        fun add(countsByCategoryId: Map<UUID, Long>, kind: TaxCategoryReferenceKind, itemNoun: String?) =
            countsByCategoryId.forEach { (categoryId, count) ->
                if (count > 0) summariesByCategoryId.getOrPut(categoryId) { mutableListOf() }
                    .add(TaxCategoryReferenceSummary(kind, count, itemNoun))
            }

        taxCategoryReferenceCounters.orderedStream()
            .filter { it.referenceKind in referenceKinds }
            .forEach { counter ->
                add(counter.countCurrentOrFutureReferences(orgTaxTypeCategoryIds, asOfDate), counter.referenceKind, null)
            }
        if (TaxCategoryReferenceKind.OVERRIDE in referenceKinds)
            itemTaxCategoryLookups.orderedStream().forEach { lookup ->
                add(lookup.countOverrides(orgTaxTypeCategoryIds, asOfDate), TaxCategoryReferenceKind.OVERRIDE, lookup.itemNoun)
            }
        return summariesByCategoryId
    }
}
