package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import java.time.LocalDate
import java.util.UUID

data class TaxTypeTriggerUpdateDto(
    val id: UUID,
    val endDate: LocalDate
)
