package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category

import app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api.OrgTaxTypeDefaultCategoryChangeDto
import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCategory
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDto
import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.util.UUID

@WithDefaultOrganizationSession
class OrgTaxTypeDefaultCategoryValidatorTest {

    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val orgTaxTypeDefaultCategoryRepository = mock(OrgTaxTypeDefaultCategoryRepository::class.java)
    private val orgTaxTypeDefaultCategoryValidator =
        OrgTaxTypeDefaultCategoryValidator(jurisdictionTaxTypeFetcher, orgTaxTypeDefaultCategoryRepository)

    private val jurisdictionTaxTypeId = UUID.randomUUID()
    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val today: LocalDate
        get() = DateTimes.Local.Now.organization()

    @Test
    fun `a default that starts after today can be deleted`() {
        val futureRow = OrgTaxTypeDefaultCategoryEntity(orgJurisdictionTaxTypeId, UUID.randomUUID(), today.plusDays(1))

        assertDoesNotThrow { orgTaxTypeDefaultCategoryValidator.validateDeletableAfterLock(futureRow) }
    }

    @Test
    fun `a default that starts today cannot be deleted, because taxes may already be written under it`() {
        val startedRow = OrgTaxTypeDefaultCategoryEntity(orgJurisdictionTaxTypeId, UUID.randomUUID(), today)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryValidator.validateDeletableAfterLock(startedRow)
        }

        assertTrue(refusal.message.contains("has not started yet"))
    }

    @Test
    fun `an ended default cannot be deleted`() {
        val endedRow = OrgTaxTypeDefaultCategoryEntity(
            orgJurisdictionTaxTypeId, UUID.randomUUID(), today.minusDays(30), today.minusDays(1)
        )

        assertThrows(LibertyGenericException::class.java) {
            orgTaxTypeDefaultCategoryValidator.validateDeletableAfterLock(endedRow)
        }
    }

    @Test
    fun `a supported category starting tomorrow is accepted`() {
        stubTaxType()

        assertDoesNotThrow { validateChangeAfterLock(TaxCategory.REDUCED, today.plusDays(1)) }
    }

    @Test
    fun `a tax type that applies to the whole transaction has no default to change`() {
        stubTaxType(taxApplicationLevel = TaxApplicationLevel.TRANSACTION, supportedTaxCategories = emptySet())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateChangeAfterLock(TaxCategory.STANDARD, today.plusDays(1))
        }

        assertTrue(refusal.message.contains("applies to the whole transaction"))
    }

    @Test
    fun `a category the tax type does not support is refused with the tax type name`() {
        stubTaxType(supportedTaxCategories = setOf(TaxCategory.STANDARD))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateChangeAfterLock(TaxCategory.EXEMPT, today.plusDays(1))
        }

        assertTrue(refusal.message.contains("VAT does not support the Exempt tax category"))
    }

    @Test
    fun `a line item tax type without supported categories is refused on support, not as a whole transaction tax`() {
        stubTaxType(supportedTaxCategories = emptySet())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateChangeAfterLock(TaxCategory.STANDARD, today.plusDays(1))
        }

        assertTrue(refusal.message.contains("VAT does not support the Standard tax category"))
    }

    @Test
    fun `a start today or earlier is refused`() {
        stubTaxType()

        listOf(today, today.minusDays(1)).forEach { startDate ->
            val refusal = assertThrows(LibertyGenericException::class.java) {
                validateChangeAfterLock(TaxCategory.REDUCED, startDate)
            }

            assertTrue(refusal.message.contains("The new default must start after today ($today)"))
        }
    }

    @Test
    fun `a start on or before the open row start is refused`() {
        val openRowStart = today.plusDays(3)
        stubHistory(row(openRowStart))

        listOf(openRowStart, openRowStart.minusDays(1)).forEach { startDate ->
            val refusal = assertThrows(LibertyGenericException::class.java) {
                validateChangeAfterLock(TaxCategory.REDUCED, startDate)
            }

            assertTrue(refusal.message.contains("The new default must start after $openRowStart"))
        }
    }

    @Test
    fun `a start after the open row start is accepted`() {
        stubHistory(row(today.plusDays(3)))

        assertDoesNotThrow { validateChangeAfterLock(TaxCategory.REDUCED, today.plusDays(4)) }
    }

    @Test
    fun `a start inside a scheduled change is refused, so nothing is inserted before it`() {
        val scheduledStart = today.plusDays(11)
        stubHistory(row(today.minusDays(30), today.plusDays(10)), row(scheduledStart))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateChangeAfterLock(TaxCategory.REDUCED, today.plusDays(5))
        }

        assertTrue(refusal.message.contains("The new default must start after $scheduledStart"))
    }

    @Test
    fun `without an open row a start on or before the latest end date is refused`() {
        val latestEndDate = today.plusDays(2)
        stubHistory(row(today.minusDays(40), today.minusDays(20)), row(today.minusDays(19), latestEndDate))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            validateChangeAfterLock(TaxCategory.REDUCED, latestEndDate)
        }

        assertTrue(refusal.message.contains("The new default must start after $latestEndDate"))
        assertDoesNotThrow { validateChangeAfterLock(TaxCategory.REDUCED, latestEndDate.plusDays(1)) }
    }

    @Test
    fun `a tax type without any default accepts any start after today`() {
        stubHistory()

        assertDoesNotThrow { validateChangeAfterLock(TaxCategory.REDUCED, today.plusDays(1)) }
    }

    private fun stubHistory(vararg rows: OrgTaxTypeDefaultCategoryEntity) {
        stubTaxType()
        `when`(orgTaxTypeDefaultCategoryRepository.findAllByOrgJurisdictionTaxTypeId(orgJurisdictionTaxTypeId)).thenReturn(rows.toList())
    }

    private fun validateChangeAfterLock(taxCategory: TaxCategory, startDate: LocalDate) =
        orgTaxTypeDefaultCategoryValidator.validateChangeAfterLock(
            OrgTaxTypeDefaultCategoryChangeDto(orgJurisdictionTaxTypeId, taxCategory, startDate),
            jurisdictionTaxTypeId
        )

    private fun stubTaxType(
        taxApplicationLevel: TaxApplicationLevel = TaxApplicationLevel.LINE_ITEM,
        supportedTaxCategories: Set<TaxCategory> = TaxCategory.entries.toSet()
    ) {
        val taxType = mock(TaxTypeDto::class.java)
        `when`(taxType.name).thenReturn("VAT")
        `when`(taxType.taxApplicationLevel).thenReturn(taxApplicationLevel)
        `when`(taxType.supportedTaxCategories()).thenReturn(supportedTaxCategories)
        `when`(jurisdictionTaxTypeFetcher.getTaxType(jurisdictionTaxTypeId)).thenReturn(taxType)
    }

    private fun row(startDate: LocalDate, endDate: LocalDate? = null) =
        OrgTaxTypeDefaultCategoryEntity(orgJurisdictionTaxTypeId, UUID.randomUUID(), startDate, endDate)
}
