package app.myliberty.easy_records.platform.business.tax_type_trigger.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.platform.business.tax_type.api.PaidBy
import app.myliberty.easy_records.platform.business.tax_type.api.TaxTrigger
import java.time.LocalDate
import java.util.UUID

data class TaxTypeTriggerResponseDto(
    val id: UUID,
    val taxTypeId: UUID,
    val taxTypeName: String,
    val trigger: TaxTrigger,
    val owningModule: Module,
    val chargesSomeone: Boolean,
    val paidBy: PaidBy?,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val status: TaxTypeTriggerStatus
)
