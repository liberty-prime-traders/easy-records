package app.myliberty.easy_records.platform.business.tax_type.api

// DEFAULT: the org tax type's default category. OVERRIDE: an item that picks its own category instead of the default.
// RATE: a tax rate. Declaration order is the order phrases appear in a refusal.
enum class TaxCategoryReferenceKind {
    DEFAULT,
    OVERRIDE,
    RATE
}
