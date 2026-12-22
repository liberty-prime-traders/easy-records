package app.myliberty.easy_records.organizations.business.core.tax_rate.api

import app.myliberty.easy_records.organizations.business.core.lock.api.OrgEntityAdvisoryLock
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeActiveGuard
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeStatus
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCache
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateCategoryScope
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateDto
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateLookup
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateMapper
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateTestSupport
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxRateValidator
import app.myliberty.easy_records.organizations.business.core.tax_rate.TaxTypeRates
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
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
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class TaxRateServiceCreateCategoryTest {

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()
    private val taxRateMapper = mock(TaxRateMapper::class.java)
    private val taxRateCache = mock(TaxRateCache::class.java)
    private val taxRateValidator = mock(TaxRateValidator::class.java)
    private val taxRateLookup = mock(TaxRateLookup::class.java)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val orgEntityAdvisoryLock = mock(OrgEntityAdvisoryLock::class.java)
    private val orgJurisdictionTaxTypeActiveGuard = mock(OrgJurisdictionTaxTypeActiveGuard::class.java)
    private val noTaxTypeRates = TaxTypeRates(emptyList())
    private val taxRateService = TaxRateService(
        taxRateMapper = taxRateMapper,
        taxRateCache = taxRateCache,
        taxRateValidator = taxRateValidator,
        taxRateLookup = taxRateLookup,
        orgJurisdictionTaxTypeFetcher = orgJurisdictionTaxTypeFetcher,
        orgJurisdictionTaxTypeActiveGuard = orgJurisdictionTaxTypeActiveGuard,
        jurisdictionTaxTypeFetcher = jurisdictionTaxTypeFetcher,
        orgTaxTypeCategoryFetcher = orgTaxTypeCategoryFetcher,
        orgEntityAdvisoryLock = orgEntityAdvisoryLock
    )

    init {
        `when`(taxRateLookup.loadRatesOf(orgJurisdictionTaxTypeId)).thenReturn(noTaxTypeRates)
    }

    @Test
    fun `a transaction level rate belongs to no category`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto()
        stubSavedRate(insertDto, null)

        taxRateService.create(insertDto)

        verify(taxRateValidator)
            .validateForCreate(insertDto, TaxRateCategoryScope.WholeTransaction, null, noTaxTypeRates)
    }

    @Test
    fun `a rate is stored under its name without extra spaces`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val paddedInsertDto = insertDto().copy(name = "  State   Tax ")
        val normalizedInsertDto = paddedInsertDto.copy(name = "State Tax")
        stubSavedRate(normalizedInsertDto, null)

        taxRateService.create(paddedInsertDto)

        verify(taxRateCache).create(normalizedInsertDto, null)
    }

    @Test
    fun `creating a rate locks the tax type the default category changes lock`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto()
        stubSavedRate(insertDto, null)

        taxRateService.create(insertDto)

        verify(orgEntityAdvisoryLock)
            .acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
    }

    @Test
    fun `a created rate is returned with its category, tax label and whether its tax type is active`() {
        stubTaxApplicationLevel(TaxApplicationLevel.LINE_ITEM)
        val insertDto = insertDto(TaxCategory.REDUCED)
        stubSavedRate(insertDto, reducedCategoryId)
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOf(reducedCategoryId)))
            .thenReturn(mapOf(reducedCategoryId to TaxCategory.REDUCED))
        val platformTaxType = mock(PlatformTaxTypeDto::class.java)
        `when`(platformTaxType.label).thenReturn("Kenya - VAT")
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(mapOf(jurisdictionTaxTypeId to platformTaxType))
        `when`(orgJurisdictionTaxTypeFetcher.findDto(orgJurisdictionTaxTypeId)).thenReturn(parentDto())
        val savedRate = taxRateCache.create(insertDto, reducedCategoryId)
        val expectedResponse = responseDto(savedRate)
        `when`(taxRateMapper.toResponseDto(savedRate, TaxCategory.REDUCED, "Kenya - VAT", true))
            .thenReturn(expectedResponse)

        assertEquals(expectedResponse, taxRateService.create(insertDto))
    }

    @Test
    fun `a rate for an inactive tax type is refused before the lock is taken and nothing is saved`() {
        doThrow(LibertyGenericException("This tax is not active."))
            .`when`(orgJurisdictionTaxTypeActiveGuard).requireActive(orgJurisdictionTaxTypeId)

        val refusal = assertThrows(LibertyGenericException::class.java) { taxRateService.create(insertDto()) }

        assertEquals("This tax is not active.", refusal.message)
        verifyNoInteractions(orgEntityAdvisoryLock, taxRateValidator)
        verify(taxRateCache, never()).create(anyNonNull<TaxRateInsertDto>(), anyNonNull<UUID>())
    }

    @Test
    fun `a rate of an inactive tax type is returned as not active`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto()
        stubSavedRate(insertDto, null)
        `when`(orgJurisdictionTaxTypeFetcher.findDto(orgJurisdictionTaxTypeId))
            .thenReturn(parentDto(OrgJurisdictionTaxTypeStatus.INACTIVE))
        val savedRate = taxRateCache.create(insertDto, null)
        val expectedResponse = responseDto(savedRate)
        `when`(taxRateMapper.toResponseDto(savedRate, null, null, false)).thenReturn(expectedResponse)

        assertEquals(expectedResponse, taxRateService.create(insertDto))
    }

    @Test
    fun `a new rate ends the open ended rate it takes over from the day before it starts`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto()
        stubSavedRate(insertDto, null)
        val openRate = savedRate(insertDto, null).copy(startDate = insertDto.startDate.minusYears(1))
        val taxTypeRates = TaxTypeRates(listOf(openRate))
        `when`(taxRateLookup.loadRatesOf(orgJurisdictionTaxTypeId)).thenReturn(taxTypeRates)

        taxRateService.create(insertDto)

        verify(taxRateValidator)
            .validateForCreate(insertDto, TaxRateCategoryScope.WholeTransaction, openRate, taxTypeRates)
        verify(taxRateCache).save(openRate.copy(endDate = insertDto.startDate.minusDays(1)))
        verify(taxRateCache, never()).createOpenEndedCopy(anyNonNull<TaxRateDto>(), anyNonNull<LocalDate>())
    }

    @Test
    fun `a rate with an end date hands the replaced rate back the day after it ends`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto().copy(endDate = LocalDate.of(2030, 3, 31))
        stubSavedRate(insertDto, null)
        val openRate = savedRate(insertDto, null).copy(startDate = insertDto.startDate.minusYears(1))
        val taxTypeRates = TaxTypeRates(listOf(openRate))
        `when`(taxRateLookup.loadRatesOf(orgJurisdictionTaxTypeId)).thenReturn(taxTypeRates)

        taxRateService.create(insertDto)

        val creationOrder = inOrder(taxRateCache)
        creationOrder.verify(taxRateCache).save(openRate.copy(endDate = insertDto.startDate.minusDays(1)))
        creationOrder.verify(taxRateCache).create(insertDto, null)
        creationOrder.verify(taxRateCache).createOpenEndedCopy(openRate, LocalDate.of(2030, 4, 1))
    }

    @Test
    fun `a new rate with nothing to take over from closes no rate`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)
        val insertDto = insertDto()
        stubSavedRate(insertDto, null)

        taxRateService.create(insertDto)

        verify(taxRateCache, never()).save(anyNonNull<TaxRateDto>())
        verify(taxRateCache, never()).createOpenEndedCopy(anyNonNull<TaxRateDto>(), anyNonNull<LocalDate>())
    }

    @Test
    fun `a transaction level rate that names a category is refused`() {
        stubTaxApplicationLevel(TaxApplicationLevel.TRANSACTION)

        assertRefused("This tax covers the whole sale, so it has no tax category. Leave it empty.") {
            taxRateService.create(insertDto(TaxCategory.STANDARD))
        }
    }

    @Test
    fun `a line item rate without a category is a Standard rate`() {
        stubTaxApplicationLevel(TaxApplicationLevel.LINE_ITEM)
        val insertDto = insertDto()
        stubSavedRate(insertDto, standardCategoryId)

        taxRateService.create(insertDto)

        verify(taxRateValidator)
            .validateForCreate(insertDto, TaxRateCategoryScope.CategoryRow(standardCategoryId), null, noTaxTypeRates)
    }

    @Test
    fun `a line item rate under the Reduced category belongs to the Reduced row`() {
        stubTaxApplicationLevel(TaxApplicationLevel.LINE_ITEM)
        val insertDto = insertDto(TaxCategory.REDUCED)
        stubSavedRate(insertDto, reducedCategoryId)

        taxRateService.create(insertDto)

        verify(taxRateValidator)
            .validateForCreate(insertDto, TaxRateCategoryScope.CategoryRow(reducedCategoryId), null, noTaxTypeRates)
        verify(taxRateCache).create(insertDto, reducedCategoryId)
    }

    @Test
    fun `a category that carries no tax cannot hold a rate`() {
        stubTaxApplicationLevel(TaxApplicationLevel.LINE_ITEM)

        listOf(TaxCategory.ZERO_RATED, TaxCategory.EXEMPT).forEach { taxCategory ->
            assertRefused("${taxCategory.label} sales carry no tax rate. Choose Standard or Reduced.") {
                taxRateService.create(insertDto(taxCategory))
            }
        }
        verifyNoInteractions(taxRateValidator)
    }

    private fun assertRefused(expectedMessage: String, action: () -> Unit) {
        val refusal = assertThrows(LibertyGenericException::class.java) { action() }
        assertEquals(expectedMessage, refusal.message)
    }

    private fun insertDto(taxCategory: TaxCategory? = null) = TaxRateInsertDto(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        taxCategory = taxCategory,
        name = "State",
        ratePercentage = BigDecimal("5"),
        rateFlatAmount = null,
        taxIsBilledToCustomerSeparately = false,
        taxIsIncludedInTaxableAmount = false,
        startDate = LocalDate.of(2030, 1, 1),
        endDate = null
    )

    private fun parentDto(status: OrgJurisdictionTaxTypeStatus = OrgJurisdictionTaxTypeStatus.ACTIVE) =
        OrgJurisdictionTaxTypeDto(
            id = orgJurisdictionTaxTypeId,
            createdById = UUID.randomUUID(),
            createdOn = OffsetDateTime.now(),
            referenceNumber = "OJTT000001",
            jurisdictionTaxTypeId = jurisdictionTaxTypeId,
            status = status,
            payableAccountCode = "2100",
        )

    private fun responseDto(taxRateDto: TaxRateDto) = TaxRateResponseDto(
        id = taxRateDto.id,
        referenceNumber = taxRateDto.referenceNumber,
        createdOn = taxRateDto.createdOn,
        orgJurisdictionTaxTypeId = taxRateDto.orgJurisdictionTaxTypeId,
        taxCategory = null,
        taxLabel = null,
        name = taxRateDto.name,
        ratePercentage = null,
        rateFlatAmount = null,
        taxIsBilledToCustomerSeparately = false,
        taxIsIncludedInTaxableAmount = false,
        startDate = taxRateDto.startDate,
        endDate = taxRateDto.endDate,
        parentIsActive = false
    )

    private fun stubTaxApplicationLevel(taxApplicationLevel: TaxApplicationLevel) {
        `when`(orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)).thenReturn(parentDto())
        `when`(jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId)).thenReturn(taxApplicationLevel)
        `when`(orgTaxTypeCategoryFetcher.requireOpenCategoryId(orgJurisdictionTaxTypeId, TaxCategory.STANDARD))
            .thenReturn(standardCategoryId)
        `when`(orgTaxTypeCategoryFetcher.requireOpenCategoryId(orgJurisdictionTaxTypeId, TaxCategory.REDUCED))
            .thenReturn(reducedCategoryId)
    }

    private fun stubSavedRate(insertDto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?) {
        val savedRate = savedRate(insertDto, orgTaxTypeCategoryId)
        `when`(taxRateCache.create(insertDto, orgTaxTypeCategoryId)).thenReturn(savedRate)
        `when`(orgTaxTypeCategoryFetcher.getTaxCategoryByIds(listOfNotNull(orgTaxTypeCategoryId)))
            .thenReturn(listOfNotNull(orgTaxTypeCategoryId).associateWith { TaxCategory.STANDARD })
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(emptyMap())
    }

    private fun savedRate(insertDto: TaxRateInsertDto, orgTaxTypeCategoryId: UUID?) = TaxRateTestSupport.taxRateDto(
        orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
        name = insertDto.name,
        startDate = insertDto.startDate,
        orgTaxTypeCategoryId = orgTaxTypeCategoryId,
        taxIsBilledToCustomerSeparately = false
    )
}
