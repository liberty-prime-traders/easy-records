package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateInsertDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateUpdateDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

@WithDefaultOrganizationSession
class TaxRateValidatorGuardsTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val taxRateLookupFixture = TaxRateLookupFixture()
    private val taxRateLookup = taxRateLookupFixture.taxRateLookup
    private val taxRateValidator = TaxRateValidator(
        orgJurisdictionTaxTypeFetcher,
        jurisdictionTaxTypeFetcher,
        taxRateLookup,
        TaxRateOverlapValidator(),
        mock(TaxRateCategoryCoverageValidator::class.java)
    )
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()

    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    @Test
    fun `a blank name is refused on create`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("Enter a name for the rate.") { validateForCreate(insertDto(name = " ")) }
    }

    @Test
    fun `a rate that is both billed separately and included in the taxable amount is refused`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("A tax can't be both included in the amount and billed separately. Choose one.") {
            validateForCreate(insertDto(billedSeparately = true, includedInTaxableAmount = true))
        }
    }

    @Test
    fun `an end date in the past is refused on create`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("The end date has already passed. Choose today or a later date.") {
            validateForCreate(insertDto(startDate = today.minusDays(10), endDate = today.minusDays(1)))
        }
    }

    @Test
    fun `an end date of today is accepted on create`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)
        stubRatesHolding()

        assertDoesNotThrow {
            validateForCreate(insertDto(startDate = today, endDate = today))
        }
    }

    @Test
    fun `a start date after the end date is refused on create`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("The start date must be before the end date. Choose a later end date.") {
            validateForCreate(insertDto(startDate = today.plusDays(10), endDate = today.plusDays(5)))
        }
    }

    @Test
    fun `a percentage tax type requires a percentage`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("Enter the rate percentage for this tax.") {
            validateForCreate(insertDto(ratePercentage = null))
        }
    }

    @Test
    fun `a negative percentage is refused`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("The rate percentage can't be negative. Enter 0 or more.") {
            validateForCreate(insertDto(ratePercentage = BigDecimal("-0.01")))
        }
    }

    @Test
    fun `a percentage above one hundred is refused and one hundred itself is accepted`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)
        stubRatesHolding()

        assertRefused("The rate percentage can't be more than 100. Enter 100 or less.") {
            validateForCreate(insertDto(ratePercentage = BigDecimal("100.01")))
        }
        assertDoesNotThrow { validateForCreate(insertDto(ratePercentage = BigDecimal("100"))) }
        assertDoesNotThrow { validateForCreate(insertDto(ratePercentage = BigDecimal.ZERO)) }
    }

    @Test
    fun `a flat amount is refused on a percentage tax type`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)

        assertRefused("This tax is charged as a percentage, so leave the flat amount empty.") {
            validateForCreate(insertDto(rateFlatAmount = Money.of(BigDecimal("1.00"))))
        }
    }

    @Test
    fun `a fixed value tax type requires a flat amount`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.FIXED_VALUE)

        assertRefused("Enter the flat amount for this tax.") {
            validateForCreate(insertDto(ratePercentage = null, rateFlatAmount = null))
        }
    }

    @Test
    fun `a percentage is refused on a fixed value tax type`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.FIXED_VALUE)

        assertRefused("This tax is charged as a flat amount, so leave the rate percentage empty.") {
            validateForCreate(
                insertDto(ratePercentage = BigDecimal("5"), rateFlatAmount = Money.of(BigDecimal("1.00")))
            )
        }
    }

    @Test
    fun `a flat amount alone is accepted on a fixed value tax type`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.FIXED_VALUE)
        stubRatesHolding()

        assertDoesNotThrow {
            validateForCreate(
                insertDto(ratePercentage = null, rateFlatAmount = Money.of(BigDecimal("1.00")))
            )
        }
    }

    @Test
    fun `a rate cannot reuse the name of a rate with no end date in another category`() {
        stubParent(TaxApplicationLevel.LINE_ITEM, TaxCalculationMethod.PERCENTAGE)
        stubRatesHolding(existingRate("Levy", today.plusDays(1), null, orgTaxTypeCategoryId = standardCategoryId))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateForCreate(insertDto(name = "levy"), TaxRateCategoryScope.CategoryRow(reducedCategoryId))
        }

        assertEquals("That name is already in use.", refusal.message)
        assertEquals(
            "Levy has no end date and uses the same name. Choose a different name.",
            (refusal.payload as MessageParts).flattenToText()
        )
    }

    @Test
    fun `a rate may reuse the name of the open rate it takes over`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)
        stubRatesHolding(existingRate("Other", today.minusDays(5), null))

        assertDoesNotThrow { validateForCreate(insertDto(name = "Other", startDate = today.plusDays(10))) }
    }

    @Test
    fun `a null name update is refused`() {
        val editedRate = existingRate("State", today.minusDays(5), null)

        assertRefused("Enter a name for the rate.") {
            taxRateValidator
                .validateForUpdate(editedRate, TaxRateUpdateDto(id = editedRate.id, name = Optional.empty()))
        }
    }

    @Test
    fun `clearing the end date of a rate that nothing follows is accepted`() {
        stubParent(TaxApplicationLevel.TRANSACTION, TaxCalculationMethod.PERCENTAGE)
        val editedRate = existingRate("State", today.minusDays(5), today.plusDays(10))
        stubRatesHolding(editedRate)

        assertDoesNotThrow {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.empty())
            )
        }
    }

    @Test
    fun `a blank name update is refused`() {
        val editedRate = existingRate("State", today.minusDays(5), null)

        assertRefused("Enter a name for the rate.") {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, name = Optional.of(""))
            )
        }
    }

    @Test
    fun `an end date update in the past is refused`() {
        val editedRate = existingRate("State", today.minusDays(5), null)

        assertRefused("The end date has already passed. Choose today or a later date.") {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.of(today.minusDays(1)))
            )
        }
    }

    @Test
    fun `an end date update before the start date is refused`() {
        val editedRate = existingRate("State", today.plusDays(10), null)

        assertRefused("The start date must be before the end date. Choose a later end date.") {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.of(today.plusDays(5)))
            )
        }
    }

    @Test
    fun `a rename alone never checks for overlap`() {
        val editedRate = existingRate("State", today.minusDays(5), today.plusDays(100))
        stubRatesHolding(editedRate, existingRate("County", today.plusDays(50), today.plusDays(60)))

        assertDoesNotThrow {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, name = Optional.of("County"))
            )
        }
    }

    @Test
    fun `an open rate cannot be renamed to the name of another open rate in any category`() {
        val editedRate = existingRate("State", today.minusDays(5), null, orgTaxTypeCategoryId = standardCategoryId)
        stubRatesHolding(
            editedRate,
            existingRate("Levy", today.minusDays(5), null, orgTaxTypeCategoryId = reducedCategoryId)
        )

        assertRefused("That name is already in use.") {
            renameTo(editedRate, "levy")
        }
    }

    @Test
    fun `an open rate keeps its name when the name is resubmitted or changes only in letter case`() {
        val editedRate = existingRate("State", today.minusDays(5), null)
        stubRatesHolding(editedRate)

        assertDoesNotThrow {
            renameTo(editedRate, "State")
            renameTo(editedRate, "STATE")
        }
    }

    @Test
    fun `a rate that ends can be renamed to the name of an open rate`() {
        val editedRate = existingRate("State", today.minusDays(5), today.plusDays(10))
        stubRatesHolding(
            editedRate,
            existingRate("Levy", today.minusDays(5), null, orgTaxTypeCategoryId = reducedCategoryId)
        )

        assertDoesNotThrow { renameTo(editedRate, "Levy") }
    }

    @Test
    fun `clearing an end date is refused while another open rate has the same name`() {
        val editedRate = existingRate(
            "Levy", today.minusDays(5), today.plusDays(10), orgTaxTypeCategoryId = standardCategoryId
        )
        stubRatesHolding(
            editedRate,
            existingRate("Levy", today.minusDays(5), null, orgTaxTypeCategoryId = reducedCategoryId)
        )

        assertRefused("That name is already in use.") {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.empty())
            )
        }
    }

    @Test
    fun `a rename that resubmits an end date already in the past is accepted`() {
        val expiredRate = existingRate("State", today.minusDays(30), today.minusDays(5))
        stubRatesHolding(expiredRate)

        assertDoesNotThrow {
            taxRateValidator.validateForUpdate(
                expiredRate,
                TaxRateUpdateDto(
                    id = expiredRate.id,
                    name = Optional.of("County"),
                    endDate = Optional.of(today.minusDays(5))
                )
            )
        }
    }

    @Test
    fun `a rate never conflicts with its own stored copy`() {
        stubParent(TaxApplicationLevel.LINE_ITEM, TaxCalculationMethod.PERCENTAGE)
        val editedRate = existingRate("State", today.minusDays(5), null)
        stubRatesHolding(editedRate)

        assertDoesNotThrow {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.of(today.plusDays(10)))
            )
        }
    }

    @Test
    fun `an end date update conflicts with any rate of the category it reaches whatever the name`() {
        stubParent(TaxApplicationLevel.LINE_ITEM, TaxCalculationMethod.PERCENTAGE)
        val editedRate = existingRate("State", today.minusDays(5), null)
        val otherNameRate = existingRate("County", today.plusDays(50), null)
        stubRatesHolding(editedRate, otherNameRate)

        assertThrows(LibertyGenericException::class.java) {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.of(today.plusDays(100)))
            )
        }
    }

    private fun renameTo(taxRateDto: TaxRateDto, newName: String) {
        val taxRateUpdateDto = TaxRateUpdateDto(id = taxRateDto.id, name = Optional.of(newName))
        taxRateValidator.validateForUpdate(taxRateDto, taxRateUpdateDto)
    }

    private fun validateForCreate(
        insertDto: TaxRateInsertDto,
        taxRateCategoryScope: TaxRateCategoryScope = TaxRateCategoryScope.WholeTransaction
    ) {
        val taxTypeRates = taxRateLookup.loadRatesOf(insertDto.orgJurisdictionTaxTypeId)
        val openRateToClose = taxTypeRates.findOpenRate(taxRateCategoryScope.orgTaxTypeCategoryId, insertDto.startDate)
        taxRateValidator.validateForCreate(insertDto, taxRateCategoryScope, openRateToClose, taxTypeRates)
    }

    private fun assertRefused(expectedMessage: String, action: () -> Unit) {
        val refusal = assertThrows(LibertyGenericException::class.java) { action() }
        assertEquals(expectedMessage, refusal.message)
    }

    private fun insertDto(
        name: String = "State",
        ratePercentage: BigDecimal? = BigDecimal("5"),
        rateFlatAmount: Money? = null,
        billedSeparately: Boolean = false,
        includedInTaxableAmount: Boolean = false,
        startDate: LocalDate = today,
        endDate: LocalDate? = null
    ) = TaxRateInsertDto(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        name = name,
        ratePercentage = ratePercentage,
        rateFlatAmount = rateFlatAmount,
        taxIsBilledToCustomerSeparately = billedSeparately,
        taxIsIncludedInTaxableAmount = includedInTaxableAmount,
        startDate = startDate,
        endDate = endDate
    )

    private fun stubRatesHolding(vararg taxRateDtos: TaxRateDto) {
        taxRateLookupFixture.holding(*taxRateDtos)
    }

    private fun stubParent(
        taxApplicationLevel: TaxApplicationLevel,
        taxCalculationMethod: TaxCalculationMethod
    ) {
        val parent = OrgJurisdictionTaxTypeDto(
            id = orgJurisdictionTaxTypeId,
            createdById = UUID.randomUUID(),
            createdOn = OffsetDateTime.now(),
            referenceNumber = "OJTT000001",
            jurisdictionTaxTypeId = jurisdictionTaxTypeId,
            payableAccountCode = "2100",
        )
        `when`(orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)).thenReturn(parent)
        `when`(jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId)).thenReturn(taxApplicationLevel)
        `when`(jurisdictionTaxTypeFetcher.getCalculationMethod(jurisdictionTaxTypeId)).thenReturn(taxCalculationMethod)
    }

    private fun existingRate(
        name: String,
        startDate: LocalDate,
        endDate: LocalDate?,
        parentId: UUID = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId: UUID? = null
    ) = TaxRateTestSupport.taxRateDto(parentId, name, startDate, endDate, orgTaxTypeCategoryId)
}
