package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import java.time.LocalDate
import java.util.UUID

data class OrgDefaultPriceBasisDto(
    val id: UUID,
    val module: Module,
    val direction: TaxDirection,
    val priceBasis: PriceBasis,
    val startDate: LocalDate,
    val endDate: LocalDate?
)
