package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategoryReferenceKind

// itemNoun is set only for OVERRIDE: each product folder names its own items, so core never does.
data class TaxCategoryReferenceSummary(
    val kind: TaxCategoryReferenceKind,
    val count: Long,
    val itemNoun: String? = null
)
