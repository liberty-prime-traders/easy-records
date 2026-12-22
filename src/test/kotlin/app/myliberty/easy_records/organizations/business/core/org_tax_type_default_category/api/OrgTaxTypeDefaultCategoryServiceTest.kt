package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import app.myliberty.easy_records.organizations.business.core.lock.api.OrgEntityAdvisoryLock
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeActiveGuard
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeDto
import app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api.OrgJurisdictionTaxTypeFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_category.api.OrgTaxTypeCategoryFetcher
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryEntity
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryRepository
import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.OrgTaxTypeDefaultCategoryValidator
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.exceptions.DeletingNonExistingRecordException
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@WithDefaultOrganizationSession
class OrgTaxTypeDefaultCategoryServiceTest {

    private val orgTaxTypeDefaultCategoryRepository = mock(OrgTaxTypeDefaultCategoryRepository::class.java)
    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val orgTaxTypeCategoryFetcher = mock(OrgTaxTypeCategoryFetcher::class.java)
    private val orgTaxTypeDefaultCategoryFetcher = mock(OrgTaxTypeDefaultCategoryFetcher::class.java)
    private val orgTaxTypeDefaultCategoryValidator = mock(OrgTaxTypeDefaultCategoryValidator::class.java)
    private val orgEntityAdvisoryLock = mock(OrgEntityAdvisoryLock::class.java)
    private val orgJurisdictionTaxTypeActiveGuard = mock(OrgJurisdictionTaxTypeActiveGuard::class.java)

    private val orgTaxTypeDefaultCategoryService = OrgTaxTypeDefaultCategoryService(
        orgTaxTypeDefaultCategoryRepository,
        orgJurisdictionTaxTypeFetcher,
        orgJurisdictionTaxTypeActiveGuard,
        orgTaxTypeCategoryFetcher,
        orgTaxTypeDefaultCategoryFetcher,
        orgTaxTypeDefaultCategoryValidator,
        orgEntityAdvisoryLock
    )

    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val standardCategoryId = UUID.randomUUID()
    private val reducedCategoryId = UUID.randomUUID()
    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    @Test
    fun `initial rows point at the open category row of their tax type`() {
        `when`(orgTaxTypeCategoryFetcher.requireOpenCategoryId(orgJurisdictionTaxTypeId, TaxCategory.STANDARD))
            .thenReturn(standardCategoryId)

        orgTaxTypeDefaultCategoryService.createInitialRows(
            listOf(OrgTaxTypeInitialDefault(orgJurisdictionTaxTypeId, TaxCategory.STANDARD, today))
        )

        val savedRow = savedRows().single()
        assertEquals(orgJurisdictionTaxTypeId, savedRow.orgJurisdictionTaxTypeId)
        assertEquals(standardCategoryId, savedRow.orgTaxTypeCategoryId)
        assertEquals(today, savedRow.startDate)
    }

    @Test
    fun `changing the default ends the open row the day before and starts the new row`() {
        stubChange(history = listOf(defaultRow(standardCategoryId, today.minusDays(30))))
        val newStart = today.plusDays(10)

        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, newStart))

        val openRowOfHistory = openRowCaptured
        assertEquals(newStart.minusDays(1), openRowOfHistory.endDate)
        val savedRow = savedSingleRow()
        assertEquals(reducedCategoryId, savedRow.orgTaxTypeCategoryId)
        assertEquals(newStart, savedRow.startDate)
        assertNull(savedRow.endDate)
    }

    @Test
    fun `an unresolvable category leaves the open row untouched`() {
        val openRow = defaultRow(standardCategoryId, today.minusDays(30))
        stubChange(history = listOf(openRow))
        `when`(orgTaxTypeCategoryFetcher.requireOpenCategoryId(orgJurisdictionTaxTypeId, TaxCategory.REDUCED))
            .thenThrow(IllegalStateException("no open row"))

        assertThrows(IllegalStateException::class.java) {
            orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(10)))
        }

        assertNull(openRow.endDate)
    }

    @Test
    fun `a first default can be set on a tax type that has none`() {
        stubChange(history = emptyList())

        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))

        assertEquals(today.plusDays(1), savedSingleRow().startDate)
    }

    @Test
    fun `a change locks the tax type`() {
        stubChange(history = listOf(defaultRow(standardCategoryId, today.minusDays(30))))

        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))

        verify(orgEntityAdvisoryLock).acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
    }

    @Test
    fun `the open row is flushed closed before the new row is saved`() {
        val openRow = defaultRow(standardCategoryId, today.minusDays(30))
        stubChange(history = listOf(openRow))

        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))

        val inOrder = inOrder(orgTaxTypeDefaultCategoryRepository)
        inOrder.verify(orgTaxTypeDefaultCategoryRepository).saveAndFlush(openRow)
        inOrder.verify(orgTaxTypeDefaultCategoryRepository).save(anyNonNull<OrgTaxTypeDefaultCategoryEntity>())
    }

    @Test
    fun `a change returns the closed row and the new row`() {
        val openRow = defaultRow(standardCategoryId, today.minusDays(30))
        stubChange(history = listOf(openRow))
        val responses = listOf(
            OrgTaxTypeDefaultCategoryResponseDto(
                id = UUID.randomUUID(),
                orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
                taxCategory = TaxCategory.REDUCED,
                taxCategoryLabel = TaxCategory.REDUCED.label,
                status = DefaultCategoryStatus.FUTURE,
                startDate = today.plusDays(5),
                endDate = null,
                rateIsMissing = false
            )
        )
        `when`(orgTaxTypeDefaultCategoryFetcher.toResponseDtos(anyNonNull<List<OrgTaxTypeDefaultCategoryEntity>>())).thenReturn(responses)

        val result = orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(5)))

        assertEquals(responses, result)
        verify(orgTaxTypeDefaultCategoryFetcher).toResponseDtos(listOf(openRow, savedNewRow))
    }

    @Test
    fun `a first default returns only the new row`() {
        stubChange(history = emptyList())
        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))

        verify(orgTaxTypeDefaultCategoryFetcher).toResponseDtos(listOf(savedNewRow))
    }

    @Test
    fun `a refused change saves nothing`() {
        stubChange(history = listOf(defaultRow(standardCategoryId, today.minusDays(30))))
        doThrow(LibertyGenericException("refused"))
            .`when`(orgTaxTypeDefaultCategoryValidator).validateChangeAfterLock(anyNonNull(), anyNonNull())

        assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today))
        }

        verifyNothingSaved()
    }

    @Test
    fun `a change on an inactive tax type is refused before the lock is taken and nothing is saved`() {
        doThrow(LibertyGenericException("This tax is not active."))
            .`when`(orgJurisdictionTaxTypeActiveGuard).requireActive(orgJurisdictionTaxTypeId)

        assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))
        }

        verifyNoInteractions(orgEntityAdvisoryLock, orgTaxTypeDefaultCategoryValidator)
        verifyNothingSaved()
    }

    @Test
    fun `the change is validated after the lock is taken`() {
        val history = listOf(defaultRow(standardCategoryId, today.minusDays(30)))
        stubChange(history = history)

        orgTaxTypeDefaultCategoryService.changeDefault(changeDto(TaxCategory.REDUCED, today.plusDays(1)))

        val inOrder = inOrder(orgEntityAdvisoryLock, orgTaxTypeDefaultCategoryValidator)
        inOrder.verify(orgEntityAdvisoryLock).acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
        inOrder.verify(orgTaxTypeDefaultCategoryValidator)
            .validateChangeAfterLock(changeDto(TaxCategory.REDUCED, today.plusDays(1)), jurisdictionTaxTypeId)
    }

    @Test
    fun `deleting the open future row reopens the row before it`() {
        val earlierRow = defaultRow(standardCategoryId, today.minusDays(30), today.plusDays(9))
        val futureRow = defaultRow(reducedCategoryId, today.plusDays(10))
        stubDelete(earlierRow, futureRow)
        val reopenedRowResponse = OrgTaxTypeDefaultCategoryResponseDto(
            id = earlierRow.id!!,
            orgJurisdictionTaxTypeId = orgJurisdictionTaxTypeId,
            taxCategory = TaxCategory.STANDARD,
            taxCategoryLabel = TaxCategory.STANDARD.label,
            status = DefaultCategoryStatus.CURRENT,
            startDate = earlierRow.startDate,
            endDate = null,
            rateIsMissing = false
        )
        `when`(orgTaxTypeDefaultCategoryFetcher.toResponseDtos(listOf(earlierRow))).thenReturn(listOf(reopenedRowResponse))

        val result = orgTaxTypeDefaultCategoryService.deleteFutureDefault(futureRow.id!!)

        assertNull(earlierRow.endDate)
        assertEquals(listOf(reopenedRowResponse), result)
    }

    @Test
    fun `deleting a middle future row stretches the row before it to the row after it`() {
        val earlierRow = defaultRow(standardCategoryId, today.minusDays(30), today.plusDays(9))
        val middleRow = defaultRow(reducedCategoryId, today.plusDays(10), today.plusDays(19))
        val laterRow = defaultRow(standardCategoryId, today.plusDays(20))
        stubDelete(earlierRow, middleRow, laterRow)

        orgTaxTypeDefaultCategoryService.deleteFutureDefault(middleRow.id!!)

        assertEquals(today.plusDays(19), earlierRow.endDate)
        assertNull(laterRow.endDate)
    }

    @Test
    fun `the delete is flushed before the row before it is extended`() {
        val earlierRow = defaultRow(standardCategoryId, today.minusDays(30), today.plusDays(9))
        val futureRow = defaultRow(reducedCategoryId, today.plusDays(10))
        stubDelete(earlierRow, futureRow)

        orgTaxTypeDefaultCategoryService.deleteFutureDefault(futureRow.id!!)

        val inOrder = inOrder(orgTaxTypeDefaultCategoryRepository)
        inOrder.verify(orgTaxTypeDefaultCategoryRepository).delete(futureRow)
        inOrder.verify(orgTaxTypeDefaultCategoryRepository).flush()
        inOrder.verify(orgTaxTypeDefaultCategoryRepository).saveAndFlush(earlierRow)
    }

    @Test
    fun `a delete locks the tax type before it validates the row`() {
        val futureRow = defaultRow(reducedCategoryId, today.plusDays(10))
        stubDelete(futureRow)

        orgTaxTypeDefaultCategoryService.deleteFutureDefault(futureRow.id!!)

        val inOrder = inOrder(orgEntityAdvisoryLock, orgTaxTypeDefaultCategoryValidator)
        inOrder.verify(orgEntityAdvisoryLock)
            .acquire(LockNamespaces.ORG_TAX_TYPE_DEFAULT_CATEGORY, orgJurisdictionTaxTypeId.toString())
        inOrder.verify(orgTaxTypeDefaultCategoryValidator).validateDeletableAfterLock(futureRow)
    }

    @Test
    fun `a refused delete removes nothing`() {
        val currentRow = defaultRow(standardCategoryId, today.minusDays(30))
        stubDelete(currentRow)
        doThrow(LibertyGenericException("refused"))
            .`when`(orgTaxTypeDefaultCategoryValidator).validateDeletableAfterLock(currentRow)

        assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryService.deleteFutureDefault(currentRow.id!!)
        }

        verify(orgTaxTypeDefaultCategoryRepository, never()).delete(anyNonNull<OrgTaxTypeDefaultCategoryEntity>())
    }

    @Test
    fun `a delete on an inactive tax type is refused before the lock is taken and removes nothing`() {
        val currentRow = defaultRow(standardCategoryId, today.plusDays(30))
        stubDelete(currentRow)
        doThrow(LibertyGenericException("This tax is not active."))
            .`when`(orgJurisdictionTaxTypeActiveGuard).requireActive(orgJurisdictionTaxTypeId)

        assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryService.deleteFutureDefault(currentRow.id!!)
        }

        verifyNoInteractions(orgEntityAdvisoryLock, orgTaxTypeDefaultCategoryValidator)
        verify(orgTaxTypeDefaultCategoryRepository, never()).delete(anyNonNull<OrgTaxTypeDefaultCategoryEntity>())
    }

    @Test
    fun `deleting a row that does not exist is refused`() {
        assertThrows(DeletingNonExistingRecordException::class.java) {
            orgTaxTypeDefaultCategoryService.deleteFutureDefault(UUID.randomUUID())
        }
    }

    @Test
    fun `a row removed while the lock was awaited is refused as a missing record`() {
        val missingRowId = UUID.randomUUID()
        `when`(orgTaxTypeDefaultCategoryRepository.findOrgJurisdictionTaxTypeIdById(missingRowId))
            .thenReturn(orgJurisdictionTaxTypeId)
        `when`(orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId))
            .thenReturn(emptyList())

        assertThrows(DeletingNonExistingRecordException::class.java) {
            orgTaxTypeDefaultCategoryService.deleteFutureDefault(missingRowId)
        }
    }

    private fun stubDelete(vararg timeline: OrgTaxTypeDefaultCategoryEntity) {
        timeline.forEach { it.id = UUID.randomUUID() }
        `when`(orgTaxTypeDefaultCategoryRepository.findOrgJurisdictionTaxTypeIdById(anyNonNull<UUID>()))
            .thenReturn(orgJurisdictionTaxTypeId)
        `when`(orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId))
            .thenReturn(timeline.toList())
    }

    private lateinit var openRowCaptured: OrgTaxTypeDefaultCategoryEntity
    private lateinit var savedNewRow: OrgTaxTypeDefaultCategoryEntity

    private fun stubChange(history: List<OrgTaxTypeDefaultCategoryEntity>) {
        `when`(orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId))
            .thenReturn(orgTaxType(orgJurisdictionTaxTypeId, jurisdictionTaxTypeId, OffsetDateTime.now()))
        `when`(orgTaxTypeDefaultCategoryRepository.findOpenDefault(orgJurisdictionTaxTypeId))
            .thenReturn(history.firstOrNull { it.endDate == null })
        `when`(orgTaxTypeCategoryFetcher.requireOpenCategoryId(orgJurisdictionTaxTypeId, TaxCategory.REDUCED))
            .thenReturn(reducedCategoryId)
        `when`(orgTaxTypeDefaultCategoryRepository.save(anyNonNull<OrgTaxTypeDefaultCategoryEntity>())).thenAnswer { invocation ->
            savedNewRow = invocation.getArgument(0)
            savedNewRow
        }
        history.firstOrNull { it.endDate == null }?.let { openRowCaptured = it }
    }

    private fun changeDto(taxCategory: TaxCategory, startDate: LocalDate) =
        OrgTaxTypeDefaultCategoryChangeDto(orgJurisdictionTaxTypeId, taxCategory, startDate)

    private fun defaultRow(orgTaxTypeCategoryId: UUID, startDate: LocalDate, endDate: LocalDate? = null) =
        OrgTaxTypeDefaultCategoryEntity(orgJurisdictionTaxTypeId, orgTaxTypeCategoryId, startDate, endDate)

    private fun orgTaxType(id: UUID, jurisdictionTaxTypeId: UUID, createdOn: OffsetDateTime) = OrgJurisdictionTaxTypeDto(
        id = id,
        createdById = UUID.randomUUID(),
        createdOn = createdOn,
        referenceNumber = "OJT000001",
        jurisdictionTaxTypeId = jurisdictionTaxTypeId,
        payableAccountCode = "002.002.001"
    )

    @Suppress("UNCHECKED_CAST")
    private fun savedRows(): List<OrgTaxTypeDefaultCategoryEntity> {
        val captor = ArgumentCaptor.forClass(Collection::class.java) as ArgumentCaptor<Collection<OrgTaxTypeDefaultCategoryEntity>>
        verify(orgTaxTypeDefaultCategoryRepository).saveAll(captor.capture())
        return captor.value.toList()
    }

    private fun savedSingleRow(): OrgTaxTypeDefaultCategoryEntity {
        val captor = ArgumentCaptor.forClass(OrgTaxTypeDefaultCategoryEntity::class.java)
        verify(orgTaxTypeDefaultCategoryRepository).save(captor.capture())
        return captor.value
    }

    private fun verifyNothingSaved() {
        verify(orgTaxTypeDefaultCategoryRepository, never()).save(anyNonNull<OrgTaxTypeDefaultCategoryEntity>())
    }
}
