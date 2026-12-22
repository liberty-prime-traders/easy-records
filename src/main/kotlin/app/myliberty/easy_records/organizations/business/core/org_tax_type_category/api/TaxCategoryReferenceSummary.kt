package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.util.business.DisplayFormatters
import java.math.BigDecimal

// itemNoun is set only for OVERRIDE: each product folder names its own items, so core never does.
data class TaxCategoryReferenceSummary(
    val kind: TaxCategoryReferenceKind,
    val count: Long,
    val itemNoun: String? = null
) {

    fun pluralizedNoun(): String {
        val noun = kind.fixedNoun ?: requireNotNull(itemNoun) {
            "An OVERRIDE summary carries the item noun of its product folder."
        }
        return DisplayFormatters.pluralize(noun, BigDecimal.valueOf(count))
    }

    fun description(): String = "$count ${pluralizedNoun()}"
}
