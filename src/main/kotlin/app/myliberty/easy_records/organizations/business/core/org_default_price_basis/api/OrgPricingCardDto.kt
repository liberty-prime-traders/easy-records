package app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import java.time.LocalDate
import java.util.UUID

data class OrgPricingCardDto(
    val module: Module,
    val direction: TaxDirection,
    val heading: String,
    val currentPriceBasis: PriceBasis?,
    val currentSince: LocalDate?,
    val rows: List<OrgDefaultPriceBasisRowDto>
) {

    // The UI keeps cards in an id-keyed store; a card is one module and direction.
    val id: String get() = "${module.name}-${direction.name}"
}

data class OrgDefaultPriceBasisRowDto(
    val id: UUID,
    val priceBasis: PriceBasis,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val status: OrgDefaultPriceBasisStatus
)

enum class OrgDefaultPriceBasisStatus { UPCOMING, ACTIVE, ENDED }
