package app.myliberty.easy_records.organizations.business.core.tax_treatment.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy

data class ResolvedTaxTreatment(
    val treatment: TaxTreatment,
    val paidBy: PaidBy?,
    val priceBasis: PriceBasis?
)
