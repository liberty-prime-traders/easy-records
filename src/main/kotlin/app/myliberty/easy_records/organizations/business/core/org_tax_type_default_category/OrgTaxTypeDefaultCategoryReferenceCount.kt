package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import java.util.UUID

interface OrgTaxTypeDefaultCategoryReferenceCount {
    val orgTaxTypeCategoryId: UUID
    val referenceCount: Long
}
