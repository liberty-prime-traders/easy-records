package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.time.LocalDate
import java.util.UUID

// Each product folder implements this for its own items. An item with no category of its own on that date is left out of
// the result, and an id the folder does not own is ignored.
interface ItemTaxCategoryLookup {

    // What this folder calls one item in refusal messages ("product"); pluralized by count.
    val itemNoun: String

    fun findTaxCategories(itemIds: Collection<UUID>, orgJurisdictionTaxTypeId: UUID, date: LocalDate): Map<UUID, TaxCategory>

    // Items of this folder whose own category is the given category row and whose override is current or future on asOfDate.
    fun countOverrides(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long>
}
