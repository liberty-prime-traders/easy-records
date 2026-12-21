package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

// noun is already pluralized for count: each product folder names its own items, so core never does.
data class TaxCategoryUsage(
    val noun: String,
    val count: Long
)
