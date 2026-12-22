package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.util.business.DateTimes
import java.time.LocalDate
import java.util.UUID

object TaxRateTestSupport {

    fun taxRateDto(
        orgJurisdictionTaxTypeId: UUID,
        name: String,
        startDate: LocalDate,
        endDate: LocalDate? = null,
        orgTaxTypeCategoryId: UUID? = null,
        taxIsBilledToCustomerSeparately: Boolean = true
    ) = TaxRateDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = DateTimes.Offset.Now.organization(),
        referenceNumber = "TR000001",
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId = orgTaxTypeCategoryId,
        name = name,
        taxIsBilledToCustomerSeparately = taxIsBilledToCustomerSeparately,
        taxIsIncludedInTaxableAmount = false,
        startDate = startDate,
        endDate = endDate
    )
}
