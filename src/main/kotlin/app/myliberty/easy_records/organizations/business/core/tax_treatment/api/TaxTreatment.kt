package app.myliberty.easy_records.organizations.business.core.tax_treatment.api

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy

enum class TaxTreatment {
    ON_TOP,
    INCLUDED,
    BUSINESS_PAID;

    companion object {

        /** Reads a snapshot taken on a tax entry; a null [paidBy] is a trigger that charges no one. */
        fun of(paidBy: PaidBy?, priceBasis: PriceBasis?): TaxTreatment = when {
            paidBy == PaidBy.BUSINESS -> BUSINESS_PAID
            priceBasis == PriceBasis.INCLUDES_TAX -> INCLUDED
            else -> ON_TOP
        }
    }
}
