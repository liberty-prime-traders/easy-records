package app.myliberty.easy_records.platform.business.tax_type.api

import java.util.UUID

data class PlatformTaxTypeDto(
    val id: UUID,
    val label: String,
    val taxRecoveryType: TaxRecoveryType,
    val taxApplicationLevel: TaxApplicationLevel,
    val supportedTaxCategories: Set<TaxCategory>
) {

    fun appliesToWholeTransaction(): Boolean = taxApplicationLevel == TaxApplicationLevel.TRANSACTION
}
