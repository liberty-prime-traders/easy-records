package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import java.time.LocalDate
import java.util.UUID

data class RateCoverageRequirement(val orgTaxTypeCategoryId: UUID, val coveredFromDate: LocalDate)
