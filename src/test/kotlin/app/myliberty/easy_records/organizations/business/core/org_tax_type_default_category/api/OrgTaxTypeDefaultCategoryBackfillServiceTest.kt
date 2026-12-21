package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryService
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class OrgTaxTypeDefaultCategoryBackfillServiceTest {

    private val orgTaxTypeDefaultCategoryRepository = mock(OrgTaxTypeDefaultCategoryRepository::class.java)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val orgTaxTypeCategoryService = mock(OrgTaxTypeCategoryService::class.java)
    private val orgTaxTypeDefaultCategoryService = mock(OrgTaxTypeDefaultCategoryService::class.java)

    private val orgTaxTypeDefaultCategoryBackfillService = OrgTaxTypeDefaultCategoryBackfillService(
        orgTaxTypeDefaultCategoryRepository,
        orgJurisdictionTaxTypeFetcher,
        jurisdictionTaxTypeFetcher,
        orgTaxTypeCategoryService,
        orgTaxTypeDefaultCategoryService
    )

    private var createdInitialDefaultRows: List<OrgTaxTypeInitialDefault> = emptyList()

    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeId = UUID.randomUUID()

    init {
        doAnswer { invocation ->
            createdInitialDefaultRows = invocation.getArgument<Collection<OrgTaxTypeInitialDefault>>(0).toList()
            null
        }.`when`(orgTaxTypeDefaultCategoryService).createInitialRows(anyNonNull<Collection<OrgTaxTypeInitialDefault>>())
    }

    @Test
    fun `a backfilled default is Standard when Standard is supported`() {
        stubOneLineItemTaxTypeWithoutDefault(TaxCategory.REDUCED, TaxCategory.STANDARD)

        orgTaxTypeDefaultCategoryBackfillService.backfillMissingDefaults()

        assertEquals(TaxCategory.STANDARD, createdInitialDefaults().single().taxCategory)
    }

    @Test
    fun `a backfilled default is the only supported category when Standard is not supported`() {
        stubOneLineItemTaxTypeWithoutDefault(TaxCategory.REDUCED)

        orgTaxTypeDefaultCategoryBackfillService.backfillMissingDefaults()

        assertEquals(TaxCategory.REDUCED, createdInitialDefaults().single().taxCategory)
    }

    @Test
    fun `a backfill refuses a tax type whose default must be chosen`() {
        stubOneLineItemTaxTypeWithoutDefault(TaxCategory.REDUCED, TaxCategory.EXEMPT)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryBackfillService.backfillMissingDefaults()
        }

        assertTrue(refusal.message.contains("Choose the default tax category"))
        verify(orgTaxTypeDefaultCategoryService, never())
            .createInitialRows(anyNonNull<Collection<OrgTaxTypeInitialDefault>>())
    }

    @Test
    fun `a backfill gives a default to each line item tax type that has none and skips the others`() {
        val withDefaultId = UUID.randomUUID()
        val transactionLevelId = UUID.randomUUID()
        val transactionJurisdictionTaxTypeId = UUID.randomUUID()
        val startDate = DateTimes.Local.Now.organization()
        `when`(orgTaxTypeDefaultCategoryRepository.findAll()).thenReturn(
            listOf(OrgTaxTypeDefaultCategoryEntity(withDefaultId, UUID.randomUUID(), startDate))
        )
        `when`(orgJurisdictionTaxTypeFetcher.getAllDtos()).thenReturn(
            listOf(
                orgTaxType(withDefaultId, UUID.randomUUID()),
                orgTaxType(orgJurisdictionTaxTypeId, jurisdictionTaxTypeId),
                orgTaxType(transactionLevelId, transactionJurisdictionTaxTypeId)
            )
        )
        `when`(jurisdictionTaxTypeFetcher.getTaxApplicationLevel(transactionJurisdictionTaxTypeId))
            .thenReturn(TaxApplicationLevel.TRANSACTION)
        `when`(jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId))
            .thenReturn(TaxApplicationLevel.LINE_ITEM)
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId))
            .thenReturn(TaxCategory.entries.toSet())

        orgTaxTypeDefaultCategoryBackfillService.backfillMissingDefaults()

        verify(orgTaxTypeCategoryService).syncWithSupportedTaxCategories()
        val initialDefault = createdInitialDefaults().single()
        assertEquals(orgJurisdictionTaxTypeId, initialDefault.orgJurisdictionTaxTypeId)
        assertEquals(startDate, initialDefault.startDate)
    }

    private fun stubOneLineItemTaxTypeWithoutDefault(vararg supportedTaxCategories: TaxCategory) {
        `when`(orgTaxTypeDefaultCategoryRepository.findAll()).thenReturn(emptyList())
        `when`(orgJurisdictionTaxTypeFetcher.getAllDtos())
            .thenReturn(listOf(orgTaxType(orgJurisdictionTaxTypeId, jurisdictionTaxTypeId)))
        `when`(jurisdictionTaxTypeFetcher.getTaxApplicationLevel(jurisdictionTaxTypeId))
            .thenReturn(TaxApplicationLevel.LINE_ITEM)
        `when`(jurisdictionTaxTypeFetcher.getSupportedTaxCategories(jurisdictionTaxTypeId))
            .thenReturn(supportedTaxCategories.toSet())
    }

    private fun orgTaxType(id: UUID, jurisdictionTaxTypeId: UUID) = OrgJurisdictionTaxTypeDto(
        id = id,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "OJT000001",
        jurisdictionTaxTypeId = jurisdictionTaxTypeId,
        payableAccountCode = "002.002.001"
    )

    private fun createdInitialDefaults(): List<OrgTaxTypeInitialDefault> {
        verify(orgTaxTypeDefaultCategoryService).createInitialRows(anyNonNull<Collection<OrgTaxTypeInitialDefault>>())
        return createdInitialDefaultRows
    }
}
