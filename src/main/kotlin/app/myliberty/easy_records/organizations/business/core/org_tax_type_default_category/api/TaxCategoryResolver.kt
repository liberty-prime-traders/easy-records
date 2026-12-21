package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnOrganizationSchema
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnOrganizationSchema(readOnly = true)
class TaxCategoryResolver(
    private val itemTaxCategoryLookups: ObjectProvider<ItemTaxCategoryLookup>,
    private val orgTaxTypeDefaultCategoryFetcher: OrgTaxTypeDefaultCategoryFetcher
) {

    // A null category means no tax: the item has no category of its own and the org tax type has no default covering the date.
    fun resolve(itemIds: Collection<UUID>, orgJurisdictionTaxTypeId: UUID, date: LocalDate): Map<UUID, TaxCategory?> {
        val itemTaxCategories = HashMap<UUID, TaxCategory>()
        itemTaxCategoryLookups.orderedStream().forEach { itemTaxCategoryLookup ->
            val itemIdsWithoutCategory = itemIds.filter { it !in itemTaxCategories }
            if (itemIdsWithoutCategory.isNotEmpty())
                itemTaxCategories.putAll(itemTaxCategoryLookup.findTaxCategories(itemIdsWithoutCategory, orgJurisdictionTaxTypeId, date))
        }
        val defaultTaxCategory by lazy { orgTaxTypeDefaultCategoryFetcher.findDefaultCategoryForDate(orgJurisdictionTaxTypeId, date) }
        return itemIds.associateWith { itemId -> itemTaxCategories[itemId] ?: defaultTaxCategory }
    }
}
