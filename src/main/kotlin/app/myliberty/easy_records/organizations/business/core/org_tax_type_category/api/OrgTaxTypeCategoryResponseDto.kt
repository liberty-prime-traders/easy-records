package app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class OrgTaxTypeCategoryResponseDto(
    val id: UUID,
    val orgJurisdictionTaxTypeId: UUID,
    val taxCategory: TaxCategory,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val offered: Boolean,
    val currentRatePercentage: BigDecimal?,
    val currentRateFlatAmount: BigDecimal?,
    val currentDefault: Boolean,
    val usedBy: List<TaxCategoryUsage>
)
