package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.time.LocalDate
import java.util.UUID

data class OrgTaxTypeDefaultCategoryChangeDto(
    val orgJurisdictionTaxTypeId: UUID,
    val taxCategory: TaxCategory,
    val startDate: LocalDate
)
