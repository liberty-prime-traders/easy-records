package app.myliberty.easy_records.locations.business.core.tax_entry.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class TaxEntrySearchResultDto(
    val id: UUID,
    val sourceReferenceNumber: String,
    val sourceType: TaxSourceType,
    val direction: TaxDirection,
    val taxTypeId: UUID,
    val taxTypeName: String,
    val jurisdictionName: String,
    val fiscalPeriodId: UUID,
    val fiscalPeriodName: String,
    val calculationMethod: TaxCalculationMethod,
    val rate: BigDecimal,
    val paidBy: PaidBy?,
    val priceBasis: PriceBasis?,
    val taxableAmount: BigDecimal,
    val resolvedTaxableBase: BigDecimal,
    val taxAmount: BigDecimal,
    val recordedOn: OffsetDateTime
)
