package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.organizations.business.core.lock.api.OrgEntityAdvisoryLock
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeActiveGuard
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateLookup
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateTestSupport
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateValidator
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

class TaxRateServiceUpdateTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val taxRateCache = mock(TaxRateCache::class.java)
    private val taxRateValidator = mock(TaxRateValidator::class.java)
    private val taxRateLookup = mock(TaxRateLookup::class.java)
    private val orgEntityAdvisoryLock = mock(OrgEntityAdvisoryLock::class.java)
    private val orgJurisdictionTaxTypeActiveGuard = mock(OrgJurisdictionTaxTypeActiveGuard::class.java)
    private val taxRateService = TaxRateService(
        taxRateMapper = mock(TaxRateMapper::class.java),
        taxRateCache = taxRateCache,
        taxRateValidator = taxRateValidator,
        taxRateLookup = taxRateLookup,
        orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java),
        orgJurisdictionTaxTypeActiveGuard = orgJurisdictionTaxTypeActiveGuard,
        jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java),
        orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java),
        orgEntityAdvisoryLock = orgEntityAdvisoryLock
    )

    @Test
    fun `an update takes the tax type lock before it reads the rate it changes`() {
        val storedRate = storedRate()
        `when`(taxRateLookup.findOrgJurisdictionTaxTypeId(storedRate.id)).thenReturn(orgJurisdictionTaxTypeId)
        `when`(taxRateLookup.findById(storedRate.id)).thenReturn(storedRate)
        `when`(taxRateCache.save(anyNonNull<TaxRateDto>())).thenReturn(storedRate)

        taxRateService.update(TaxRateUpdateDto(id = storedRate.id, endDate = Optional.of(LocalDate.of(2031, 1, 1))))

        val readOrder = inOrder(orgEntityAdvisoryLock, taxRateLookup)
        readOrder.verify(orgEntityAdvisoryLock)
            .acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
        readOrder.verify(taxRateLookup).findById(storedRate.id)
    }

    @Test
    fun `updating a rate that does not exist locks nothing`() {
        val unknownRateId = UUID.randomUUID()
        `when`(taxRateLookup.findOrgJurisdictionTaxTypeId(unknownRateId)).thenReturn(null)

        assertThrows(UpdatingNonExistingRecordException::class.java) {
            taxRateService.update(TaxRateUpdateDto(id = unknownRateId, name = Optional.of("Levy")))
        }
        verifyNoInteractions(orgEntityAdvisoryLock)
    }

    @Test
    fun `a rate of an inactive tax type is refused before the lock is taken and nothing is saved`() {
        val storedRate = storedRate()
        `when`(taxRateLookup.findOrgJurisdictionTaxTypeId(storedRate.id)).thenReturn(orgJurisdictionTaxTypeId)
        doThrow(LibertyGenericException("This tax is not active."))
            .`when`(orgJurisdictionTaxTypeActiveGuard).requireActive(orgJurisdictionTaxTypeId)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxRateService.update(TaxRateUpdateDto(id = storedRate.id, name = Optional.of("Levy")))
        }

        assertEquals("This tax is not active.", refusal.message)
        verifyNoInteractions(orgEntityAdvisoryLock)
        verify(taxRateCache, never()).save(anyNonNull<TaxRateDto>())
    }

    @Test
    fun `an update that changes nothing is refused before anything is read`() {
        assertThrows(LibertyGenericException::class.java) {
            taxRateService.update(TaxRateUpdateDto(id = UUID.randomUUID()))
        }
        verifyNoInteractions(taxRateLookup, orgEntityAdvisoryLock)
        verify(taxRateCache, never()).save(anyNonNull<TaxRateDto>())
    }

    private fun storedRate() = TaxRateTestSupport.taxRateDto(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        name = "State",
        startDate = LocalDate.of(2030, 1, 1),
        taxIsBilledToCustomerSeparately = false
    )
}
