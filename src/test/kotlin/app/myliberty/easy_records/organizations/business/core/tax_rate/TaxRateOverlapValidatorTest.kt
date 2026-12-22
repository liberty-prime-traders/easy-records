package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

@WithDefaultOrganizationSession
class TaxRateOverlapValidatorTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()
    private val taxRateLookupFixture = TaxRateLookupFixture()
    private val taxRateLookup = taxRateLookupFixture.taxRateLookup
    private val taxRateOverlapValidator = TaxRateOverlapValidator()

    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    @Test
    fun `an open ended rate overlapping an expiring rate names its expiry`() {
        val expiringRate = existingRate("Other", today.minusDays(5), today.plusDays(30))
        stubRatesHolding(expiringRate)

        assertOverlapRefused(
            "Other starts on ${expiringRate.startDate} and expires on ${expiringRate.endDate}. " +
                "Change the dates so the two rates don't overlap."
        ) { validateForCreate(startDate = today) }
    }

    @Test
    fun `an open ended rate overlapping an open ended rate says it never expires`() {
        val openRate = existingRate("Other", today.plusDays(5), null)
        stubRatesHolding(openRate)

        assertOverlapRefused(
            "Other starts on ${openRate.startDate} and never expires. " +
                "Change the dates so the two rates don't overlap."
        ) { validateForCreate(startDate = today) }
    }

    @Test
    fun `a rate that expired before the new start does not overlap`() {
        stubRatesHolding(existingRate("Old", today.minusDays(30), today.minusDays(1)))

        assertDoesNotThrow { validateForCreate(startDate = today) }
    }

    @Test
    fun `a rate that ends on the day another starts overlaps it`() {
        stubRatesHolding(existingRate("Later", today.plusDays(10), null))

        assertThrows(LibertyGenericException::class.java) {
            validateForCreate(startDate = today, endDate = today.plusDays(10))
        }
        assertDoesNotThrow { validateForCreate(startDate = today, endDate = today.plusDays(9)) }
    }

    @Test
    fun `a rate under another tax type never overlaps`() {
        stubRatesHolding(existingRate("Other", today.minusDays(5), null, UUID.randomUUID()))

        assertDoesNotThrow { validateForCreate(startDate = today) }
    }

    @Test
    fun `rates of different categories never overlap`() {
        stubRatesHolding(
            existingRate("State Tax", today.minusDays(5), today.plusDays(30), orgTaxTypeCategoryId = reducedCategoryId)
        )

        assertDoesNotThrow { validateForCreate(startDate = today, categoryId = standardCategoryId) }
        assertThrows(LibertyGenericException::class.java) {
            validateForCreate(startDate = today, categoryId = reducedCategoryId)
        }
    }

    @Test
    fun `rates of one category overlap whatever their names`() {
        stubRatesHolding(
            existingRate("State Tax", today.minusDays(5), today.plusDays(30), orgTaxTypeCategoryId = standardCategoryId)
        )

        assertThrows(LibertyGenericException::class.java) {
            validateForCreate(startDate = today, categoryId = standardCategoryId)
        }
    }

    @Test
    fun `a rate that starts after an open ended rate takes over from it`() {
        stubRatesHolding(existingRate("Other", today.minusDays(5), null))

        assertDoesNotThrow { validateForCreate(startDate = today.plusDays(10)) }
    }

    @Test
    fun `a rate that takes over from an open ended rate cannot start today or earlier`() {
        stubRatesHolding(existingRate("Other", today.minusDays(5), null))

        val refusal = assertThrows(LibertyGenericException::class.java) { validateForCreate(startDate = today) }

        assertEquals("The new rate must start later.", refusal.message)
        assertEquals(
            "Other has no end date, so the new rate replaces it. It must start after today, $today. " +
                "Choose a later start date.",
            (refusal.payload as MessageParts).flattenToText()
        )
    }

    @Test
    fun `a rate that takes over still overlaps another rate that follows the open ended one`() {
        stubRatesHolding(
            existingRate("Open", today.minusDays(5), null),
            existingRate("Scheduled", today.plusDays(20), today.plusDays(30))
        )

        assertOverlapRefused(
            "Scheduled starts on ${today.plusDays(20)} and expires on ${today.plusDays(30)}. " +
                "Change the dates so the two rates don't overlap."
        ) { validateForCreate(startDate = today.plusDays(25)) }
    }

    @Test
    fun `a new end date never conflicts with the rate's own stored copy`() {
        val editedRate = existingRate("State", today.minusDays(5), null)
        stubRatesHolding(editedRate)

        assertDoesNotThrow {
            taxRateOverlapValidator.validateEndDateChange(editedRate, today.plusDays(10), loadedRates())
        }
    }

    @Test
    fun `a new end date conflicts with a later rate of the category it reaches`() {
        val editedRate = existingRate("State", today.minusDays(5), today.plusDays(10))
        stubRatesHolding(editedRate, existingRate("County", today.plusDays(50), null))

        assertThrows(LibertyGenericException::class.java) {
            taxRateOverlapValidator.validateEndDateChange(editedRate, today.plusDays(100), loadedRates())
        }
        assertThrows(LibertyGenericException::class.java) {
            taxRateOverlapValidator.validateEndDateChange(editedRate, null, loadedRates())
        }
        assertDoesNotThrow {
            taxRateOverlapValidator.validateEndDateChange(editedRate, today.plusDays(49), loadedRates())
        }
    }

    private fun validateForCreate(startDate: LocalDate, endDate: LocalDate? = null, categoryId: UUID? = null) {
        val taxTypeRates = loadedRates()
        val openRateToClose = taxTypeRates.findOpenRate(categoryId, startDate)
        taxRateOverlapValidator.validateForCreate(taxTypeRates, categoryId, startDate, endDate, openRateToClose)
    }

    private fun loadedRates() = taxRateLookup.loadRatesOf(orgJurisdictionTaxTypeId)

    private fun assertOverlapRefused(expectedDetails: String, action: () -> Unit) {
        val refusal = assertThrows(LibertyGenericException::class.java) { action() }
        assertEquals("These dates overlap another rate.", refusal.message)
        assertEquals(expectedDetails, (refusal.payload as MessageParts).flattenToText())
    }

    private fun stubRatesHolding(vararg taxRateDtos: TaxRateDto) {
        taxRateLookupFixture.holding(*taxRateDtos)
    }

    private fun existingRate(
        name: String,
        startDate: LocalDate,
        endDate: LocalDate?,
        parentId: UUID = orgJurisdictionTaxTypeId,
        orgTaxTypeCategoryId: UUID? = null
    ) = TaxRateTestSupport.taxRateDto(parentId, name, startDate, endDate, orgTaxTypeCategoryId)
}
