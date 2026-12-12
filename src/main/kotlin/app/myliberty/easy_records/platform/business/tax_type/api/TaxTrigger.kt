package app.myliberty.easy_records.platform.business.tax_type.api

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.tax_entry.api.TaxDirection
import app.myliberty.easy_records.util.enums.HasCode

enum class TaxTrigger(
    override val code: String,
    val owningModule: Module,
    val direction: TaxDirection
) : HasCode {
    SALE("SAL", Module.SALES, TaxDirection.OUTPUT),
    DELIVERY("DEL", Module.INVENTORY_MANAGEMENT, TaxDirection.INPUT);

    fun chargesSomeone(): Boolean = direction == TaxDirection.OUTPUT
}
