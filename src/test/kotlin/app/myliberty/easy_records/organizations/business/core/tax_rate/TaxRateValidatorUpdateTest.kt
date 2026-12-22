package app.myliberty.easy_records.organizations.business.core.tax_rate

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.api.TaxRateUpdateDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

@WithDefaultOrganizationSession
class TaxRateValidatorUpdateTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val taxRateLookupFixture = TaxRateLookupFixture()
    private val taxRateLookup = taxRateLookupFixture.taxRateLookup
    private val taxRateCategoryCoverageValidator = mock(TaxRateCategoryCoverageValidator::class.java)
    private val taxRateValidator = TaxRateValidator(
        orgJurisdictionTaxTypeFetcher,
        jurisdictionTaxTypeFetcher,
        taxRateLookup,
        TaxRateOverlapValidator(),
        taxRateCategoryCoverageValidator
    )

    private val farFuture = LocalDate.now().plusYears(5)
    private val editedRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = null)
    private val laterRate = taxRate(name = "County", startDate = farFuture.minusYears(1), endDate = null)

    @Test
    fun `an end date that reaches a transaction level rate of another name is refused`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        stubRatesHolding(editedRate, laterRate)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxRateValidator.validateForUpdate(editedRate, endDateUpdate(farFuture))
        }

        assertEquals("These dates overlap another rate.", refusal.message)
        assertEquals(
            "County starts on ${laterRate.startDate} and never expires. " +
                "Change the dates so the two rates don't overlap.",
            (refusal.payload as MessageParts).flattenToText()
        )
    }

    @Test
    fun `clearing an end date that would reach a later rate is refused`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        stubRatesHolding(editedRate, laterRate)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxRateValidator.validateForUpdate(
                editedRate,
                TaxRateUpdateDto(id = editedRate.id, endDate = Optional.empty())
            )
        }

        assertEquals("These dates overlap another rate.", refusal.message)
    }

    @Test
    fun `a new end date is checked against the coverage of its category`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        stubRatesHolding(editedRate)
        val newEndDate = farFuture.minusYears(2)

        taxRateValidator.validateForUpdate(editedRate, endDateUpdate(newEndDate))

        verify(taxRateCategoryCoverageValidator).validateEndDateKeepsCategoryCovered(editedRate, newEndDate)
    }

    @Test
    fun `an end date that stays as it is and a cleared end date skip the coverage check`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val endedRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = farFuture)
        stubRatesHolding(endedRate)

        taxRateValidator.validateForUpdate(endedRate, endDateUpdate(farFuture))
        taxRateValidator.validateForUpdate(endedRate, TaxRateUpdateDto(id = endedRate.id, endDate = Optional.empty()))

        verifyNoInteractions(taxRateCategoryCoverageValidator)
    }

    @Test
    fun `an update applied with a new end date and no name changes only the end date`() {
        val openRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = null)

        val updatedRate = TaxRateUpdateDto(id = openRate.id, endDate = Optional.of(farFuture)).applyTo(openRate)

        assertEquals(farFuture, updatedRate.endDate)
        assertEquals("State", updatedRate.name)
    }

    @Test
    fun `an update applied with a name and no end date keeps the end date`() {
        val endedRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = farFuture)

        val updatedRate = TaxRateUpdateDto(id = endedRate.id, name = Optional.of("Region")).applyTo(endedRate)

        assertEquals("Region", updatedRate.name)
        assertEquals(farFuture, updatedRate.endDate)
    }

    @Test
    fun `an update applied with a padded name keeps the name without extra spaces`() {
        val endedRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = farFuture)

        val updatedRate = TaxRateUpdateDto(id = endedRate.id, name = Optional.of("  Region   Tax ")).applyTo(endedRate)

        assertEquals("Region Tax", updatedRate.name)
    }

    @Test
    fun `an update applied with a cleared end date leaves the rate open ended`() {
        val endedRate = taxRate(name = "State", startDate = LocalDate.now().minusYears(1), endDate = farFuture)

        val updatedRate = TaxRateUpdateDto(id = endedRate.id, endDate = Optional.empty()).applyTo(endedRate)

        assertNull(updatedRate.endDate)
    }

    @Test
    fun `an end date that stops before the next transaction level rate is accepted`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        stubRatesHolding(editedRate, laterRate)

        assertDoesNotThrow { taxRateValidator.validateForUpdate(editedRate, endDateUpdate(farFuture.minusYears(2))) }
    }

    @Test
    fun `an update that changes neither name nor end date skips the overlap check`() {
        taxRateValidator.validateForUpdate(editedRate, TaxRateUpdateDto(id = editedRate.id))

        verifyNoInteractions(taxRateLookupFixture.taxRateRepository)
    }

    private fun endDateUpdate(endDate: LocalDate) = TaxRateUpdateDto(id = editedRate.id, endDate = Optional.of(endDate))

    private fun stubRatesHolding(vararg taxRateDtos: TaxRateDto) {
        taxRateLookupFixture.holding(*taxRateDtos)
    }

    private fun stubTaxApplicationLevel(taxApplicationLevel: TaxApplicationLevel) {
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
    }

    private fun taxRate(name: String, startDate: LocalDate, endDate: LocalDate?) =
        TaxRateTestSupport.taxRateDto(orgJurisdictionTaxTypeId, name, startDate, endDate)
}
