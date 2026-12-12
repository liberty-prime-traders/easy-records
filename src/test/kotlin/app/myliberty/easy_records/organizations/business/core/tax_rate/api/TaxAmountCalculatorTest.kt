package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.organizations.business.core.org_default_price_basis.api.PriceBasis
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxAmountCalculator.ActiveTaxTypeForCalculation
import app.myliberty.easy_records.organizations.business.core.tax_treatment.api.ResolvedTaxTreatment
import app.myliberty.easy_records.organizations.business.core.tax_treatment.api.TaxTreatment
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

@WithDefaultOrganizationSession
class TaxAmountCalculatorTest {

    @Test
    fun `a percentage rate with more than two decimals is applied without rounding the rate first`() {
        val taxCalculationResult = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("1000"),
            activeTaxTypes = listOf(percentageTax("7.125", taxIsIncludedInTaxableAmount = false)),
        )

        assertEquals(BigDecimal("71.25"), taxCalculationResult.entries.single().taxAmount)
    }

    @Test
    fun `an included percentage tax and its base add up to the gross to the cent`() {
        listOf(
            Triple("107.13", "7.125", "100.00" to "7.13"),
            Triple("19.99", "8.25", "18.47" to "1.52"),
            Triple("250.00", "7.5", "232.56" to "17.44"),
            Triple("5.00", "8.875", "4.59" to "0.41"),
        ).forEach { (gross, ratePercentage, baseAndTax) ->
            val taxCalculationEntry = TaxAmountCalculator.calculate(
                taxableAmount = BigDecimal(gross),
                activeTaxTypes = listOf(percentageTax(ratePercentage, taxIsIncludedInTaxableAmount = true)),
            ).entries.single()

            assertEquals(BigDecimal(baseAndTax.first), taxCalculationEntry.resolvedTaxableBase)
            assertEquals(BigDecimal(baseAndTax.second), taxCalculationEntry.taxAmount)
            assertEquals(BigDecimal(gross), taxCalculationEntry.resolvedTaxableBase + taxCalculationEntry.taxAmount)
        }
    }

    @Test
    fun `several included percentage taxes share the tax left after the base and still add up to the gross`() {
        val taxCalculationEntries = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("19.99"),
            activeTaxTypes = listOf(
                percentageTax("5", taxIsIncludedInTaxableAmount = true),
                percentageTax("3.25", taxIsIncludedInTaxableAmount = true),
            ),
        ).entries

        assertEquals(BigDecimal("19.99"), taxCalculationEntries.first().resolvedTaxableBase + taxCalculationEntries.sumOf { it.taxAmount })
    }

    @Test
    fun `several included 0 percent taxes leave the whole amount as the base and tax nothing`() {
        val taxCalculationResult = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("19.99"),
            activeTaxTypes = listOf(
                percentageTax("0", taxIsIncludedInTaxableAmount = true),
                percentageTax("0", taxIsIncludedInTaxableAmount = true),
            ),
        )

        assertEquals(listOf(BigDecimal("0.00"), BigDecimal("0.00")), taxCalculationResult.entries.map { it.taxAmount })
        assertEquals(listOf(BigDecimal("19.99"), BigDecimal("19.99")), taxCalculationResult.entries.map { it.resolvedTaxableBase })
        assertEquals(BigDecimal("0.00"), taxCalculationResult.taxBilled)
    }

    @Test
    fun `an included 0 percent tax beside a nonzero one takes no share of the tax`() {
        val taxCalculationEntries = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("107.13"),
            activeTaxTypes = listOf(
                percentageTax("0", taxIsIncludedInTaxableAmount = true),
                percentageTax("7.125", taxIsIncludedInTaxableAmount = true),
            ),
        ).entries

        assertEquals(BigDecimal("0.00"), taxCalculationEntries.first().taxAmount)
        assertEquals(BigDecimal("7.13"), taxCalculationEntries.last().taxAmount)
    }

    @Test
    fun `a fixed value tax is its flat amount rounded to the money scale whatever the taxable amount`() {
        val taxCalculationEntry = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("500.00"),
            activeTaxTypes = listOf(flatTax("2.505", taxIsIncludedInTaxableAmount = false)),
        ).entries.single()

        assertEquals(0, BigDecimal("2.51").compareTo(taxCalculationEntry.taxAmount))
        assertEquals(0, BigDecimal("500.00").compareTo(taxCalculationEntry.resolvedTaxableBase))
    }

    @Test
    fun `an included fixed value tax is taken out of the gross before the included percentage tax`() {
        val taxCalculationResult = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("110.00"),
            activeTaxTypes = listOf(
                flatTax("10.00", taxIsIncludedInTaxableAmount = true),
                percentageTax("10", taxIsIncludedInTaxableAmount = true),
            ),
        )
        val flatEntry = taxCalculationResult.entries.first()
        val percentageEntry = taxCalculationResult.entries.last()

        assertEquals(0, BigDecimal("90.91").compareTo(percentageEntry.resolvedTaxableBase))
        assertEquals(0, BigDecimal("10.00").compareTo(flatEntry.taxAmount))
        assertEquals(0, BigDecimal("9.09").compareTo(percentageEntry.taxAmount))
        assertEquals(
            0,
            BigDecimal("110.00").compareTo(percentageEntry.resolvedTaxableBase + flatEntry.taxAmount + percentageEntry.taxAmount)
        )
    }

    @Test
    fun `a percentage tax without a percentage is refused instead of taxing nothing`() {
        val taxWithoutPercentage = percentageTax("5", taxIsIncludedInTaxableAmount = false)
            .copy(activeTaxRateDto = ActiveTaxRateDto(null, null, true, false))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            TaxAmountCalculator.calculate(BigDecimal("100.00"), listOf(taxWithoutPercentage))
        }

        assertEquals("Tax rate missing ratePercentage", refusal.message)
    }

    @Test
    fun `a fixed value tax without a flat amount is refused instead of taxing nothing`() {
        val taxWithoutFlatAmount = flatTax("5", taxIsIncludedInTaxableAmount = false)
            .copy(activeTaxRateDto = ActiveTaxRateDto(null, null, true, false))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            TaxAmountCalculator.calculate(BigDecimal("100.00"), listOf(taxWithoutFlatAmount))
        }

        assertEquals("Tax rate missing rateFlatAmount", refusal.message)
    }

    @Test
    fun `only taxes billed separately count toward the amount billed to the customer`() {
        val billedSeparately = percentageTax("10", taxIsIncludedInTaxableAmount = false)
        val notBilledSeparately = percentageTax("5", taxIsIncludedInTaxableAmount = false)
            .copy(resolvedTaxTreatment = ResolvedTaxTreatment(TaxTreatment.BUSINESS_PAID, PaidBy.BUSINESS, null))

        val taxCalculationResult = TaxAmountCalculator.calculate(BigDecimal("100.00"), listOf(billedSeparately, notBilledSeparately))

        assertEquals(listOf(TaxTreatment.ON_TOP, TaxTreatment.BUSINESS_PAID), taxCalculationResult.entries.map { it.treatment })
        assertEquals(0, BigDecimal("10.00").compareTo(taxCalculationResult.taxBilled))
    }

    @Test
    fun `included percentage taxes split the tax by rate and give the rounding remainder to the last one`() {
        val taxCalculationEntries = TaxAmountCalculator.calculate(
            taxableAmount = BigDecimal("10.00"),
            activeTaxTypes = listOf(
                percentageTax("10", taxIsIncludedInTaxableAmount = true),
                percentageTax("10", taxIsIncludedInTaxableAmount = true),
            ),
        ).entries

        assertEquals(listOf(BigDecimal("0.84"), BigDecimal("0.83")), taxCalculationEntries.map { it.taxAmount })
    }

    private fun flatTax(rateFlatAmount: String, taxIsIncludedInTaxableAmount: Boolean) = ActiveTaxTypeForCalculation(
        orgJurisdictionTaxTypeId = UUID.randomUUID(),
        jurisdictionTaxTypeId = UUID.randomUUID(),
        calculationMethod = TaxCalculationMethod.FIXED_VALUE,
        activeTaxRateDto = ActiveTaxRateDto(
            ratePercentage = null,
            rateFlatAmount = BigDecimal(rateFlatAmount),
        ),
        resolvedTaxTreatment = treatmentOf(taxIsIncludedInTaxableAmount),
    )

    private fun percentageTax(ratePercentage: String, taxIsIncludedInTaxableAmount: Boolean) = ActiveTaxTypeForCalculation(
        orgJurisdictionTaxTypeId = UUID.randomUUID(),
        jurisdictionTaxTypeId = UUID.randomUUID(),
        calculationMethod = TaxCalculationMethod.PERCENTAGE,
        activeTaxRateDto = ActiveTaxRateDto(
            ratePercentage = BigDecimal(ratePercentage),
            rateFlatAmount = null,
        ),
        resolvedTaxTreatment = treatmentOf(taxIsIncludedInTaxableAmount),
    )

    private fun treatmentOf(taxIsIncludedInTaxableAmount: Boolean) =
        if (taxIsIncludedInTaxableAmount) ResolvedTaxTreatment(TaxTreatment.INCLUDED, PaidBy.PAYER, PriceBasis.INCLUDES_TAX)
        else ResolvedTaxTreatment(TaxTreatment.ON_TOP, PaidBy.PAYER, PriceBasis.EXCLUDES_TAX)
}
