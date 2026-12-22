package app.myliberty.easy_records.platform.business.tax_type.api

import java.time.OffsetDateTime
import java.util.UUID

data class TaxTypeDto(
    val id: UUID,
    val createdById: UUID,
    val createdOn: OffsetDateTime,
    val referenceNumber: String,
    val name: String,
    val description: String? = null,
    val calculationMethod: TaxCalculationMethod,
    val taxRecoveryType: TaxRecoveryType,
    val taxApplicationLevel: TaxApplicationLevel,
    val taxTriggers: Set<TaxTrigger>,
    val code: TaxTypeCode
) {

    fun supportedTaxCategories(): Set<TaxCategory> = TaxTypeDefinitions.supportedCategoriesOf(code, taxApplicationLevel)
}
