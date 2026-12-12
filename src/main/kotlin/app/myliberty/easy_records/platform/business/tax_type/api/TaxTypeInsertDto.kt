package app.myliberty.easy_records.platform.business.tax_type.api

data class TaxTypeInsertDto(
    val name: String,
    val description: String? = null,
    val calculationMethod: TaxCalculationMethod,
    val taxRecoveryType: TaxRecoveryType,
    val taxApplicationLevel: TaxApplicationLevel,
    val supportedTaxCategories: Set<TaxCategory> = emptySet()
)
