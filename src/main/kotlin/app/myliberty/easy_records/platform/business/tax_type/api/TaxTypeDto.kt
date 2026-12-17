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
    val supportedTaxCategories: Set<TaxCategory>,
    val code: TaxTypeCode? = null
)
