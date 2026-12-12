package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnPlatformSchema
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerMapper
import app.myliberty.easy_records.platform.business.tax_type_trigger.TaxTypeTriggerRepository
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.UUID

@Service
@TransactionalOnPlatformSchema(readOnly = true)
class TaxTypeTriggerFetcher(
    private val taxTypeTriggerRepository: TaxTypeTriggerRepository,
    private val taxTypeTriggerMapper: TaxTypeTriggerMapper
) {

    fun findCovering(taxTypeId: UUID, trigger: TaxTrigger, date: LocalDate): TaxTypeTriggerDto? =
        taxTypeTriggerRepository.findAllByTaxTypeId(taxTypeId)
            .map { taxTypeTriggerMapper.toDto(it) }
            .find { it.trigger == trigger && it.covers(date) }

    fun findCoveringForTaxTypes(taxTypeIds: Collection<UUID>, trigger: TaxTrigger, date: LocalDate): Map<UUID, TaxTypeTriggerDto> =
        taxTypeTriggerRepository.findAllByTaxTypeIdIn(taxTypeIds)
            .map { taxTypeTriggerMapper.toDto(it) }
            .filter { it.trigger == trigger && it.covers(date) }
            .associateBy { it.taxTypeId }
}
