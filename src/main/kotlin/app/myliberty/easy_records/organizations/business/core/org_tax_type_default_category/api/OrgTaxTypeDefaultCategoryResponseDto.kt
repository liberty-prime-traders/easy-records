package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.time.LocalDate
import java.util.UUID

data class OrgTaxTypeDefaultCategoryResponseDto(
    val id: UUID,
    val orgJurisdictionTaxTypeId: UUID,
    val taxCategory: TaxCategory,
    val taxCategoryLabel: String,
    val status: DefaultCategoryStatus,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val rateIsMissing: Boolean
)
