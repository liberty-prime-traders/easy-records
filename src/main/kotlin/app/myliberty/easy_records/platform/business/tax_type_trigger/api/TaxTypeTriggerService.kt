package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerEntity
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerMapper
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerRepository
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnPlatformSchema
class TaxTypeTriggerService(
    private val taxTypeTriggerRepository: TaxTypeTriggerRepository,
    private val taxTypeTriggerMapper: TaxTypeTriggerMapper,
    private val taxTypeFetcher: TaxTypeFetcher
) {

    @TransactionalOnPlatformSchema(readOnly = true)
    fun getAll(taxTypeId: UUID?): List<TaxTypeTriggerResponseDto> {
        val namesByTaxTypeId = taxTypeFetcher.getAllDtos().associate { it.id to it.name }
        val entities = if (taxTypeId == null) taxTypeTriggerRepository.findAll()
        else taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)
        return entities
            .map { toResponseDto(it, namesByTaxTypeId[it.taxTypeId] ?: "") }
            .sortedWith(
                compareBy<TaxTypeTriggerResponseDto> { it.taxTypeName.lowercase() }
                    .thenBy { it.trigger.code }
                    .thenByDescending { it.startDate }
            )
    }

    fun create(insertDto: TaxTypeTriggerInsertDto): TaxTypeTriggerResponseDto {
        val taxType = taxTypeFetcher.getAllDtos().find { it.id == insertDto.taxTypeId }
            ?: throw LibertyGenericException("Tax type does not exist")
        requirePaidByMatchesTrigger(insertDto)
        if (insertDto.endDate != null && insertDto.endDate.isBefore(insertDto.startDate))
            throw LibertyGenericException("End date must not be before the start date")

        val overlapping = taxTypeTriggerRepository.findAllByTaxTypeId(insertDto.taxTypeId)
            .filter { it.trigger == insertDto.trigger }
            .filter { overlaps(it, insertDto.startDate, insertDto.endDate) }
        val refused = overlapping.filterNot { isOpenAndStartedEarlier(it, insertDto.startDate) }
        if (refused.isNotEmpty())
            throw LibertyGenericException(
                "${taxType.name} already has a ${insertDto.trigger.name.lowercase()} trigger that overlaps these dates"
            )
        overlapping.forEach { it.endDate = insertDto.startDate.minusDays(1) }
        taxTypeTriggerRepository.saveAllAndFlush(overlapping)

        val saved = taxTypeTriggerRepository.save(taxTypeTriggerMapper.toEntity(insertDto))
        return toResponseDto(saved, taxType.name)
    }

    fun update(updateDto: TaxTypeTriggerUpdateDto): TaxTypeTriggerResponseDto {
        val existing = taxTypeTriggerRepository.findById(updateDto.id).orElseThrow { UpdatingNonExistingRecordException() }
        if (existing.endDate != null) throw LibertyGenericException("This tax trigger has already ended")
        if (updateDto.endDate.isBefore(existing.startDate))
            throw LibertyGenericException("End date must not be before the start date")
        existing.endDate = updateDto.endDate
        val saved = taxTypeTriggerRepository.save(existing)
        val taxTypeName = taxTypeFetcher.getAllDtos().find { it.id == saved.taxTypeId }?.name ?: ""
        return toResponseDto(saved, taxTypeName)
    }

    private fun requirePaidByMatchesTrigger(insertDto: TaxTypeTriggerInsertDto) {
        val needsAnswer = insertDto.trigger.chargesSomeone()
        if (needsAnswer && insertDto.paidBy == null)
            throw LibertyGenericException("Who pays is required for a trigger that charges someone")
        if (!needsAnswer && insertDto.paidBy != null)
            throw LibertyGenericException("Who pays does not apply to a trigger that charges no one")
    }

    private fun overlaps(row: TaxTypeTriggerEntity, startDate: LocalDate, endDate: LocalDate?): Boolean {
        val rowStartsBeforeNewEnds = endDate == null || !row.startDate.isAfter(endDate)
        val newStartsBeforeRowEnds = row.endDate == null || !startDate.isAfter(row.endDate!!)
        return rowStartsBeforeNewEnds && newStartsBeforeRowEnds
    }

    private fun isOpenAndStartedEarlier(row: TaxTypeTriggerEntity, startDate: LocalDate): Boolean =
        row.endDate == null && row.startDate.isBefore(startDate)

    private fun toResponseDto(entity: TaxTypeTriggerEntity, taxTypeName: String): TaxTypeTriggerResponseDto {
        val today = DateTimes.Local.Now.system()
        val status = when {
            entity.startDate.isAfter(today) -> TaxTypeTriggerStatus.UPCOMING
            entity.endDate != null && entity.endDate!!.isBefore(today) -> TaxTypeTriggerStatus.ENDED
            else -> TaxTypeTriggerStatus.ACTIVE
        }
        return TaxTypeTriggerResponseDto(
            id = requireNotNull(entity.id),
            taxTypeId = entity.taxTypeId,
            taxTypeName = taxTypeName,
            trigger = entity.trigger,
            owningModule = entity.trigger.owningModule,
            chargesSomeone = entity.trigger.chargesSomeone(),
            paidBy = entity.paidBy,
            startDate = entity.startDate,
            endDate = entity.endDate,
            status = status
        )
    }
}
