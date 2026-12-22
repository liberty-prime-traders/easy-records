package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.time.LocalDate
import java.util.UUID

// An id the folder does not own is ignored, and an item with no category of its own on the date is left out.
interface ItemTaxCategoryLookup {

    val itemNoun: String

    fun findTaxCategories(itemIds: Collection<UUID>, orgJurisdictionTaxTypeId: UUID, date: LocalDate): Map<UUID, TaxCategory>

    fun countOverrides(orgTaxTypeCategoryIds: Collection<UUID>, asOfDate: LocalDate): Map<UUID, Long>
}
