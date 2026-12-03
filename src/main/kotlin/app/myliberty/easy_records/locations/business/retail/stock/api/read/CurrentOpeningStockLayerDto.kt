package app.myliberty.easy_records.locations.business.retail.stock.api.read

import java.math.BigDecimal
import java.util.UUID

data class CurrentOpeningStockLayerDto(
    val stockEntryId: UUID,
    val documentReference: String,
    val storageBatchSize: BigDecimal,
    val batchCost: BigDecimal,
    val unitId: UUID,
    val storageUnitsPerUserProvidedUnit: Long,
)
