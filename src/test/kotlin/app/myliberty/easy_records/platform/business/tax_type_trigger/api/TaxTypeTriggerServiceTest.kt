package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxApplicationLevel
import app.myliberty.easy_records.platform.business.tax_type.api.TaxCalculationMethod
import app.myliberty.easy_records.platform.business.tax_type.api.TaxRecoveryType
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeDto
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerEntity
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerMapperImpl
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerRepository
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class TaxTypeTriggerServiceTest {

    private val taxTypeId = UUID.randomUUID()
    private val taxTypeTriggerRepository = mock(TaxTypeTriggerRepository::class.java)
    private val taxTypeFetcher = mock(TaxTypeFetcher::class.java)
    private val taxTypeTriggerService = TaxTypeTriggerService(
        taxTypeTriggerRepository = taxTypeTriggerRepository,
        taxTypeTriggerMapper = TaxTypeTriggerMapperImpl(),
        taxTypeFetcher = taxTypeFetcher
    )

    init {
        `when`(taxTypeFetcher.getAllDtos()).thenReturn(listOf(taxTypeDto()))
        `when`(taxTypeTriggerRepository.save(org.mockito.ArgumentMatchers.any(TaxTypeTriggerEntity::class.java)))
            .thenAnswer { it.getArgument<TaxTypeTriggerEntity>(0).also { saved -> saved.id = UUID.randomUUID() } }
    }

    @Test
    fun `a trigger that charges someone needs the who pays answer`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeTriggerService.create(insertDto(TaxTrigger.SALE, paidBy = null))
        }

        assertEquals("Who pays is required for a trigger that charges someone", refusal.message)
    }

    @Test
    fun `a trigger that charges no one refuses the who pays answer`() {
        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeTriggerService.create(insertDto(TaxTrigger.DELIVERY, paidBy = PaidBy.PAYER))
        }

        assertEquals("Who pays does not apply to a trigger that charges no one", refusal.message)
    }

    @Test
    fun `a new row ends the earlier open row the day before its start date`() {
        val earlierOpenRow = existingRow(TaxTrigger.SALE, LocalDate.of(2025, 1, 1), endDate = null)
        `when`(taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)).thenReturn(listOf(earlierOpenRow))

        taxTypeTriggerService.create(insertDto(TaxTrigger.SALE, paidBy = PaidBy.BUSINESS, startDate = LocalDate.of(2026, 1, 1)))

        assertEquals(LocalDate.of(2025, 12, 31), earlierOpenRow.endDate)
    }

    @Test
    fun `a row that overlaps a closed row is refused and nothing is ended`() {
        val closedRow = existingRow(TaxTrigger.SALE, LocalDate.of(2025, 1, 1), endDate = LocalDate.of(2026, 6, 30))
        `when`(taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)).thenReturn(listOf(closedRow))

        assertThrows(LibertyGenericException::class.java) {
            taxTypeTriggerService.create(insertDto(TaxTrigger.SALE, paidBy = PaidBy.PAYER, startDate = LocalDate.of(2026, 1, 1)))
        }

        verify(taxTypeTriggerRepository, never()).saveAllAndFlush(org.mockito.ArgumentMatchers.anyList())
    }

    @Test
    fun `a row that starts on the same day as the open row is refused`() {
        val openRow = existingRow(TaxTrigger.SALE, LocalDate.of(2026, 1, 1), endDate = null)
        `when`(taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)).thenReturn(listOf(openRow))

        assertThrows(LibertyGenericException::class.java) {
            taxTypeTriggerService.create(insertDto(TaxTrigger.SALE, paidBy = PaidBy.BUSINESS, startDate = LocalDate.of(2026, 1, 1)))
        }
    }

    @Test
    fun `rows of another trigger never overlap`() {
        val deliveryRow = existingRow(TaxTrigger.DELIVERY, LocalDate.of(2025, 1, 1), endDate = null)
        `when`(taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)).thenReturn(listOf(deliveryRow))

        taxTypeTriggerService.create(insertDto(TaxTrigger.SALE, paidBy = PaidBy.PAYER, startDate = LocalDate.of(2026, 1, 1)))

        assertEquals(null, deliveryRow.endDate)
    }

    @Test
    fun `an update only sets the end date of an open row`() {
        val openRow = existingRow(TaxTrigger.SALE, LocalDate.of(2025, 1, 1), endDate = null)
        `when`(taxTypeTriggerRepository.findById(openRow.id!!)).thenReturn(Optional.of(openRow))

        val response = taxTypeTriggerService.update(TaxTypeTriggerUpdateDto(openRow.id!!, LocalDate.of(2026, 3, 31)))

        assertEquals(LocalDate.of(2026, 3, 31), response.endDate)
        assertEquals(PaidBy.PAYER, openRow.paidBy)
    }

    @Test
    fun `a row that already ended cannot be changed`() {
        val endedRow = existingRow(TaxTrigger.SALE, LocalDate.of(2025, 1, 1), endDate = LocalDate.of(2025, 12, 31))
        `when`(taxTypeTriggerRepository.findById(endedRow.id!!)).thenReturn(Optional.of(endedRow))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            taxTypeTriggerService.update(TaxTypeTriggerUpdateDto(endedRow.id!!, LocalDate.of(2026, 3, 31)))
        }

        assertEquals("This tax trigger has already ended", refusal.message)
    }

    private fun insertDto(
        trigger: TaxTrigger,
        paidBy: PaidBy?,
        startDate: LocalDate = LocalDate.of(2026, 1, 1)
    ) = TaxTypeTriggerInsertDto(taxTypeId, trigger, paidBy, startDate)

    private fun existingRow(trigger: TaxTrigger, startDate: LocalDate, endDate: LocalDate?) =
        TaxTypeTriggerEntity(taxTypeId, trigger, if (trigger.chargesSomeone()) true else null, startDate, endDate)
            .also { it.id = UUID.randomUUID() }

    private fun taxTypeDto() = TaxTypeDto(
        id = taxTypeId,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "TT000001",
        name = "VAT",
        calculationMethod = TaxCalculationMethod.PERCENTAGE,
        taxRecoveryType = TaxRecoveryType.RECOVERABLE,
        taxApplicationLevel = TaxApplicationLevel.LINE_ITEM,
        supportedTaxCategories = emptySet()
    )
}
