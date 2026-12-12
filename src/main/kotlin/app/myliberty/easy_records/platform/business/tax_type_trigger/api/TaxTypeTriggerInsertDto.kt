package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import java.time.LocalDate
import java.util.UUID

data class TaxTypeTriggerInsertDto(
    val taxTypeId: UUID,
    val trigger: TaxTrigger,
    val paidBy: PaidBy? = null,
    val startDate: LocalDate,
    val endDate: LocalDate? = null
)
