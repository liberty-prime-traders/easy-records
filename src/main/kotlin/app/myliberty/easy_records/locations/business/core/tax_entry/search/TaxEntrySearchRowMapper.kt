package app.myliberty.easy_records.locations.business.core.tax_entry.search

import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import jakarta.persistence.Tuple
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxSourceType
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.util.business.mappers.DateQualifier
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

object TaxEntrySearchRowMapper {

    fun fromTuple(tuple: Tuple): TaxEntrySearchRawRow = TaxEntrySearchRawRow(
        id = tuple.get("id", UUID::class.java),
        sourceReferenceNumber = tuple.get("source_reference_number", String::class.java),
        sourceType = TaxSourceType.entries.first { it.code == tuple.get("source_type", String::class.java) },
        direction = TaxDirection.entries.first { it.code == tuple.get("direction", String::class.java) },
        taxTypeId = tuple.get("tax_type_id", UUID::class.java),
        taxTypeName = tuple.get("tax_type_name", String::class.java),
        jurisdictionName = tuple.get("jurisdiction_name", String::class.java),
        fiscalPeriodId = tuple.get("fiscal_period_id", UUID::class.java),
        calculationMethod = TaxCalculationMethod.entries.first { it.code == tuple.get("calculation_method", String::class.java) },
        rate = tuple.get("rate", BigDecimal::class.java),
        paidBy = tuple.get("paid_by", String::class.java)?.let { code -> PaidBy.entries.first { it.code == code } },
        priceBasis = tuple.get("price_basis", String::class.java)?.let { code -> PriceBasis.entries.first { it.code == code } },
        taxableAmount = tuple.get("taxable_amount", BigDecimal::class.java),
        resolvedTaxableBase = tuple.get("resolved_taxable_base", BigDecimal::class.java),
        taxAmount = tuple.get("tax_amount", BigDecimal::class.java),
        createdOn = requireNotNull(DateQualifier.toOffsetDateTime(tuple.get("created_on", Instant::class.java)))
    )

    fun summaryFromTuple(tuple: Tuple): TaxEntrySourceTypeSummaryRawRow = TaxEntrySourceTypeSummaryRawRow(
        fiscalPeriodId = tuple.get("fiscal_period_id", UUID::class.java),
        taxTypeId = tuple.get("tax_type_id", UUID::class.java),
        taxTypeName = tuple.get("tax_type_name", String::class.java),
        jurisdictionName = tuple.get("jurisdiction_name", String::class.java),
        sourceType = TaxSourceType.entries.first { it.code == tuple.get("source_type", String::class.java) },
        entryCount = tuple.get("entry_count", Number::class.java).toLong(),
        taxableAmount = tuple.get("taxable_amount", BigDecimal::class.java),
        taxAmount = tuple.get("tax_amount", BigDecimal::class.java)
    )
}
