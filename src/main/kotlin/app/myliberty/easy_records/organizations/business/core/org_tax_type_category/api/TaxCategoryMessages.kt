package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind
import app.myliberty.easy_records.util.business.DisplayFormatters
import java.math.BigDecimal

object TaxCategoryMessages {

    fun label(taxCategory: TaxCategory): String = when (taxCategory) {
        TaxCategory.STANDARD -> "Standard"
        TaxCategory.REDUCED -> "Reduced"
        TaxCategory.ZERO_RATED -> "Zero-rated"
        TaxCategory.EXEMPT -> "Exempt"
    }

    fun rateEndRefused(taxCategory: TaxCategory, taxTypeLabel: String, references: List<TaxCategoryReferenceSummary>): String {
        val categoryLabel = label(taxCategory)
        return "You can't end this rate yet. It is the only active $categoryLabel rate for $taxTypeLabel, " +
            "and $categoryLabel is still used by ${joinedWithAnd(references.map(::phrase))}. " +
            "Move those to another tax category first."
    }

    // Organizations of one removed category, each with the references it still holds.
    fun removalRefused(referencesByOrganizationNameByTaxCategory: Map<TaxCategory, List<Pair<String, List<TaxCategoryReferenceSummary>>>>): String {
        val categorySentences = referencesByOrganizationNameByTaxCategory.map { (taxCategory, organizations) ->
            val organizationsText = organizations.joinToString("; ") { (organizationName, references) ->
                "$organizationName: ${references.joinToString(", ") { phrase(it) }}"
            }
            "${label(taxCategory)} is still in use. $organizationsText."
        }
        val ask = if (referencesByOrganizationNameByTaxCategory.size == 1) {
            "Ask these organizations to move off it first."
        } else {
            "Ask these organizations to move off them first."
        }
        return categorySentences.joinToString(" ") + " " + ask
    }

    private fun phrase(summary: TaxCategoryReferenceSummary): String = when (summary.kind) {
        TaxCategoryReferenceKind.DEFAULT -> counted(summary.count, "default")
        TaxCategoryReferenceKind.OVERRIDE -> counted(
            summary.count,
            requireNotNull(summary.itemNoun) {
                "An OVERRIDE summary carries the item noun of its product folder."
            }
        )
        TaxCategoryReferenceKind.RATE -> counted(summary.count, "tax rate")
    }

    private fun counted(count: Long, noun: String): String =
        "$count ${DisplayFormatters.pluralize(noun, BigDecimal.valueOf(count))}"

    private fun joinedWithAnd(phrases: List<String>): String =
        if (phrases.size < 2) phrases.joinToString("")
        else phrases.dropLast(1).joinToString(", ") + " and " + phrases.last()
}
