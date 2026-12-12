package app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType

data class AvailableTaxTypeData(
    val taxRecoveryType: TaxRecoveryType,
    val taxApplicationLevel: TaxApplicationLevel,
    val supportedTaxCategories: Set<TaxCategory>
)
