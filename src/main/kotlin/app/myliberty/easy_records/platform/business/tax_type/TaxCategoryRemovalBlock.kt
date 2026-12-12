package app.myliberty.easy_records.platform.business.tax_type

import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.TaxCategoryReferenceSummary
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.util.UUID

data class TaxCategoryRemovalBlock(
    val taxCategory: TaxCategory,
    val organizations: List<BlockingOrganization>
) {

    data class BlockingOrganization(
        val organizationId: UUID,
        val organizationName: String,
        val references: List<TaxCategoryReferenceSummary>
    )
}
