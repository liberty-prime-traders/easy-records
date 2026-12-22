package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateUpdateDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.util.MessageBlock
import app.myliberty.easy_records.util.MessagePart
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@Component
class TaxRateValidator(
    private val orgJurisdictionTaxTypeFetcher: OrgJurisdictionTaxTypeFetcher,
    private val jurisdictionTaxTypeFetcher: JurisdictionTaxTypeFetcher,
    private val taxRateLookup: TaxRateLookup,
    private val taxRateOverlapValidator: TaxRateOverlapValidator,
    private val taxRateCategoryCoverageValidator: TaxRateCategoryCoverageValidator
) {

    fun validateForCreate(
        taxRateInsertDto: TaxRateInsertDto,
        taxRateCategoryScope: TaxRateCategoryScope,
        openRateToClose: TaxRateDto?,
        taxTypeRates: TaxTypeRates
    ) {
        validateNameIsNotBlank(taxRateInsertDto.name)
        validateDates(taxRateInsertDto.startDate, taxRateInsertDto.endDate)
        validateBillingAndInclusionAreNotBothTrue(
            taxRateInsertDto.taxIsBilledToCustomerSeparately,
            taxRateInsertDto.taxIsIncludedInTaxableAmount
        )
        val parent = orgJurisdictionTaxTypeFetcher.getDto(taxRateInsertDto.orgJurisdictionTaxTypeId)
        validateRateValue(
            parent.jurisdictionTaxTypeId,
            taxRateInsertDto.ratePercentage,
            taxRateInsertDto.rateFlatAmount?.toBigDecimal()
        )
        taxRateOverlapValidator.validateForCreate(
            taxTypeRates,
            taxRateCategoryScope.orgTaxTypeCategoryId,
            taxRateInsertDto.startDate,
            taxRateInsertDto.endDate,
            openRateToClose
        )
        validateNameIsNotUsedByAnOpenRate(taxTypeRates, taxRateInsertDto.name, openRateToClose?.id)
    }

    fun validateForUpdate(taxRateDto: TaxRateDto, taxRateUpdateDto: TaxRateUpdateDto) {
        val updatedName = taxRateUpdateDto.name?.orElseThrow { LibertyGenericException("Enter a name for the rate.") }
            ?: taxRateDto.name
        validateNameIsNotBlank(updatedName)
        val updatedEndDate = taxRateUpdateDto.applyTo(taxRateDto).endDate
        val taxTypeRates by lazy { taxRateLookup.loadRatesOf(taxRateDto.orgJurisdictionTaxTypeId) }
        val endDateChanged = updatedEndDate != taxRateDto.endDate
        if (endDateChanged)
            validateEndDateChange(taxRateDto, updatedEndDate, taxTypeRates)
        val nameChanged = !StringUtils.isEquivalent(updatedName, taxRateDto.name)
        if (updatedEndDate == null && (nameChanged || endDateChanged))
            validateNameIsNotUsedByAnOpenRate(taxTypeRates, updatedName, taxRateDto.id)
    }

    private fun validateEndDateChange(taxRateDto: TaxRateDto, updatedEndDate: LocalDate?, taxTypeRates: TaxTypeRates) {
        validateDates(taxRateDto.startDate, updatedEndDate)
        if (updatedEndDate != null)
            taxRateCategoryCoverageValidator.validateEndDateKeepsCategoryCovered(taxRateDto, updatedEndDate)
        taxRateOverlapValidator.validateEndDateChange(taxRateDto, updatedEndDate, taxTypeRates)
    }

    private fun validateBillingAndInclusionAreNotBothTrue(
        taxIsBilledToCustomerSeparately: Boolean,
        taxIsIncludedInTaxableAmount: Boolean
    ) {
        if (taxIsBilledToCustomerSeparately && taxIsIncludedInTaxableAmount)
            throw LibertyGenericException(
                "A tax can't be both included in the amount and billed separately. Choose one."
            )
    }

    private fun validateNameIsNotBlank(name: String) {
        StringUtils.requireHasValue(name, "Enter a name for the rate.")
    }

    private fun validateDates(startDate: LocalDate, endDate: LocalDate?) {
        if (endDate != null && endDate.isBefore(DateTimes.Local.Now.organization()))
            throw LibertyGenericException("The end date has already passed. Choose today or a later date.")
        if (endDate != null && startDate.isAfter(endDate))
            throw LibertyGenericException("The start date must be before the end date. Choose a later end date.")
    }

    private fun validateNameIsNotUsedByAnOpenRate(taxTypeRates: TaxTypeRates, name: String, excludedRateId: UUID?) {
        val openRateWithSameName = taxTypeRates.findOpenRateWithName(name, excludedRateId)
        if (openRateWithSameName != null)
            throw LibertyGenericException(
                MessageParts.ofBlocks(
                    MessageBlock.text(
                        "That name is already in use.",
                        MessagePart.bold(openRateWithSameName.name),
                        MessagePart.plain(" has no end date and uses the same name.")
                    ),
                    MessageBlock.text(MessagePart.plain("Choose a different name."))
                )
            )
    }

    private fun validateRateValue(
        jurisdictionTaxTypeId: UUID,
        ratePercentage: BigDecimal?,
        rateFlatAmount: BigDecimal?
    ) {
        when (jurisdictionTaxTypeFetcher.getCalculationMethod(jurisdictionTaxTypeId)) {
            TaxCalculationMethod.PERCENTAGE -> {
                if (ratePercentage == null)
                    throw LibertyGenericException("Enter the rate percentage for this tax.")
                if (ratePercentage < BigDecimal.ZERO)
                    throw LibertyGenericException("The rate percentage can't be negative. Enter 0 or more.")
                if (ratePercentage > BigDecimal.valueOf(100))
                    throw LibertyGenericException("The rate percentage can't be more than 100. Enter 100 or less.")
                if (rateFlatAmount != null)
                    throw LibertyGenericException(
                        "This tax is charged as a percentage, so " +
                            "leave the flat amount empty."
                    )
            }
            TaxCalculationMethod.FIXED_VALUE -> {
                if (rateFlatAmount == null)
                    throw LibertyGenericException("Enter the flat amount for this tax.")
                if (ratePercentage != null)
                    throw LibertyGenericException(
                        "This tax is charged as a flat amount, so " +
                            "leave the rate percentage empty."
                    )
            }
        }
    }

}
