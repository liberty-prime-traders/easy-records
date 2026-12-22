package app.myliberty.easy_records.platform.business.tax_type.api

// The seeder inserts method, recovery, level and triggers once and never rewrites them;
// only name and description are restored. Supported categories are read from here, never stored.
data class TaxTypeDefinition(
    val code: TaxTypeCode,
    val name: String,
    val description: String,
    val calculationMethod: TaxCalculationMethod,
    val taxRecoveryType: TaxRecoveryType,
    val taxApplicationLevel: TaxApplicationLevel,
    val taxTriggers: Set<TaxTrigger>,
    val supportedCategories: Set<TaxCategory>
) {
    init {
        require(supportedCategories.isEmpty() == (taxApplicationLevel == TaxApplicationLevel.TRANSACTION))
    }
}

object TaxTypeDefinitions {

    val VAT = TaxTypeDefinition(
        code = TaxTypeCode.VAT,
        name = "VAT",
        description = "Value added tax",
        calculationMethod = TaxCalculationMethod.PERCENTAGE,
        taxRecoveryType = TaxRecoveryType.RECOVERABLE,
        taxApplicationLevel = TaxApplicationLevel.LINE_ITEM,
        taxTriggers = setOf(TaxTrigger.SALE, TaxTrigger.DELIVERY),
        supportedCategories = TaxCategory.entries.toSet()
    )

    val TOT = TaxTypeDefinition(
        code = TaxTypeCode.TOT,
        name = "TOT",
        description = "Turnover tax",
        calculationMethod = TaxCalculationMethod.PERCENTAGE,
        taxRecoveryType = TaxRecoveryType.NON_RECOVERABLE,
        taxApplicationLevel = TaxApplicationLevel.TRANSACTION,
        taxTriggers = setOf(TaxTrigger.SALE),
        supportedCategories = emptySet()
    )

    val all: List<TaxTypeDefinition> = listOf(VAT, TOT)

    fun supportedCategoriesOf(code: TaxTypeCode, taxApplicationLevel: TaxApplicationLevel): Set<TaxCategory> {
        val definition = all.firstOrNull { it.code == code }
        if (definition != null) {
            return definition.supportedCategories
        }
        return if (taxApplicationLevel == TaxApplicationLevel.LINE_ITEM) TaxCategory.entries.toSet() else emptySet()
    }
}
