package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.organizations.business.core.account.api.AccountService
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.OrgJurisdictionTaxTypeCache
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.TaxAccountsValidator
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeInitialDefault
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class OrgJurisdictionTaxTypeServiceCategoriesTest {

    private val orgJurisdictionTaxTypeCache = mock(OrgJurisdictionTaxTypeCache::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val taxAccountsValidator = mock(TaxAccountsValidator::class.java)
    private val accountService = mock(AccountService::class.java)
    private val orgTaxTypeDefaultCategoryService = mock(OrgTaxTypeDefaultCategoryService::class.java)
    private val orgTaxTypeCategoryService = mock(OrgTaxTypeCategoryService::class.java)

    private val orgJurisdictionTaxTypeService = OrgJurisdictionTaxTypeService(
        orgJurisdictionTaxTypeCache,
        jurisdictionTaxTypeFetcher,
        taxAccountsValidator,
        accountService,
        orgTaxTypeDefaultCategoryService,
        orgTaxTypeCategoryService
    )

    private val lineItemLinkId = UUID.randomUUID()
    private val transactionLinkId = UUID.randomUUID()
    private val lineItemOrgTaxTypeId = UUID.randomUUID()
    private val transactionOrgTaxTypeId = UUID.randomUUID()

    @Test
    fun `a line item tax type gets a row per supported category and an initial default`() {
        stubPlatform()
        stubSaved(savedOrgTaxType(lineItemOrgTaxTypeId, lineItemLinkId))

        orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.REDUCED)))

        verify(orgTaxTypeCategoryService).createCategories(lineItemOrgTaxTypeId, TaxCategory.entries.toSet(), DateTimes.Local.Now.organization())
        verify(orgTaxTypeDefaultCategoryService).createInitialRows(
            listOf(OrgTaxTypeInitialDefault(lineItemOrgTaxTypeId, TaxCategory.REDUCED, DateTimes.Local.Now.organization()))
        )
    }

    @Test
    fun `a transaction level tax type gets neither categories nor a default`() {
        stubPlatform()
        stubSaved(savedOrgTaxType(transactionOrgTaxTypeId, transactionLinkId))

        orgJurisdictionTaxTypeService.createAll(listOf(insertDto(transactionLinkId, null)))

        verify(orgTaxTypeCategoryService, never()).createCategories(anyNonNull(), anyNonNull(), anyNonNull())
        verify(orgTaxTypeDefaultCategoryService).createInitialRows(emptyList())
    }

    @Test
    fun `a default category is refused for a transaction level tax type and nothing is saved`() {
        stubPlatform()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(transactionLinkId, TaxCategory.STANDARD)))
        }

        assertTrue(refusal.message.contains("Transaction tax applies to the whole transaction, so it has no default tax category"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `a line item tax type without a default category is refused and nothing is saved`() {
        stubPlatform()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, null)))
        }

        assertTrue(refusal.message.contains("Line tax needs a default tax category"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `a default category the tax type does not support is refused and nothing is saved`() {
        stubPlatform()
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(
            mapOf(
                lineItemLinkId to PlatformTaxTypeDto(
                    lineItemLinkId, "Line tax", TaxRecoveryType.NON_RECOVERABLE, TaxApplicationLevel.LINE_ITEM, setOf(TaxCategory.STANDARD)
                )
            )
        )

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.EXEMPT)))
        }

        assertTrue(refusal.message.contains("Line tax does not support the Exempt tax category"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `the response carries the level and supported categories of the platform tax type`() {
        stubPlatform()
        stubSaved(savedOrgTaxType(lineItemOrgTaxTypeId, lineItemLinkId))

        val response = orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.STANDARD))).single()

        assertEquals(TaxApplicationLevel.LINE_ITEM, response.taxApplicationLevel)
        assertEquals(TaxCategory.entries.toSet(), response.supportedTaxCategories)
    }

    @Test
    fun `the same tax type twice in one request is refused and nothing is saved`() {
        stubPlatform()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(
                listOf(insertDto(lineItemLinkId, TaxCategory.STANDARD), insertDto(lineItemLinkId, TaxCategory.STANDARD))
            )
        }

        assertTrue(refusal.message.contains("Duplicate jurisdiction tax type in request: Line tax"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `a tax type stopped on its jurisdiction is refused and nothing is saved`() {
        stubPlatform()
        `when`(jurisdictionTaxTypeFetcher.getActiveIds()).thenReturn(setOf(transactionLinkId))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.STANDARD)))
        }

        assertTrue(refusal.message.contains("Jurisdiction tax type not found or is already stopped: Line tax"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `a tax type the organization already registered is refused and nothing is saved`() {
        stubPlatform()
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(listOf(savedOrgTaxType(lineItemOrgTaxTypeId, lineItemLinkId)))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.STANDARD)))
        }

        assertTrue(refusal.message.contains("Line tax is already registered for this organization"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `an unknown jurisdiction tax type is refused`() {
        stubPlatform()
        val unknownLinkId = UUID.randomUUID()

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeService.createAll(listOf(insertDto(unknownLinkId, null)))
        }

        assertTrue(refusal.message.contains("Jurisdiction tax type not found: $unknownLinkId"))
        verify(orgJurisdictionTaxTypeCache, never()).createAll(anyNonNull())
    }

    @Test
    fun `the accounts of every new registration are validated against its platform tax type`() {
        stubPlatform()
        stubSaved(savedOrgTaxType(lineItemOrgTaxTypeId, lineItemLinkId))
        `when`(accountService.getAccountNamesByCode()).thenReturn(mapOf("002.002.001" to "Payable"))

        val response = orgJurisdictionTaxTypeService.createAll(listOf(insertDto(lineItemLinkId, TaxCategory.STANDARD))).single()

        verify(taxAccountsValidator).validate("002.002.001", null, jurisdictionTaxTypeFetcher.buildIndex().getValue(lineItemLinkId))
        assertEquals("002.002.001", response.payableAccountCode)
        assertEquals("Payable", response.payableAccount)
        assertEquals("OJT000001", response.referenceNumber)
    }

    @Test
    fun `a registration whose platform tax type is gone cannot be listed`() {
        stubPlatform()
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(listOf(savedOrgTaxType(lineItemOrgTaxTypeId, UUID.randomUUID())))

        val refusal = assertThrows(LibertyGenericException::class.java) { orgJurisdictionTaxTypeService.getAll() }

        assertTrue(refusal.message.contains("Jurisdiction tax type not found"))
    }

    private fun stubPlatform() {
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(
            mapOf(
                lineItemLinkId to PlatformTaxTypeDto(
                    lineItemLinkId, "Line tax", TaxRecoveryType.NON_RECOVERABLE, TaxApplicationLevel.LINE_ITEM, TaxCategory.entries.toSet()
                ),
                transactionLinkId to PlatformTaxTypeDto(
                    transactionLinkId, "Transaction tax", TaxRecoveryType.NON_RECOVERABLE, TaxApplicationLevel.TRANSACTION, emptySet()
                )
            )
        )
        `when`(jurisdictionTaxTypeFetcher.getActiveIds()).thenReturn(setOf(lineItemLinkId, transactionLinkId))
        `when`(orgJurisdictionTaxTypeCache.getAll()).thenReturn(emptyList())
        `when`(accountService.getAccountNamesByCode()).thenReturn(emptyMap())
    }

    private fun stubSaved(savedDto: OrgJurisdictionTaxTypeDto) {
        `when`(orgJurisdictionTaxTypeCache.createAll(anyNonNull<Collection<OrgJurisdictionTaxTypeInsertDto>>())).thenReturn(listOf(savedDto))
    }

    private fun insertDto(jurisdictionTaxTypeId: UUID, defaultTaxCategory: TaxCategory?) = OrgJurisdictionTaxTypeInsertDto(
        jurisdictionTaxTypeId = jurisdictionTaxTypeId,
        payableAccountCode = "002.002.001",
        defaultTaxCategory = defaultTaxCategory
    )

    private fun savedOrgTaxType(id: UUID, jurisdictionTaxTypeId: UUID) = OrgJurisdictionTaxTypeDto(
        id = id,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "OJT000001",
        jurisdictionTaxTypeId = jurisdictionTaxTypeId,
        payableAccountCode = "002.002.001"
    )
}
