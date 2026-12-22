package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

// OVERRIDE has no fixed noun: each product folder names its own items.
enum class TaxCategoryReferenceKind(val fixedNoun: String?) {
    DEFAULT("default"),
    OVERRIDE(null),
    RATE("tax rate")
}
