package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.math.BigDecimal
import java.util.UUID

data class StockCountLineSurplusCostDto(
    val unitCost: BigDecimal,
    val unitId: UUID,
    val storageUnitsPerUserProvidedUnit: Long
)
