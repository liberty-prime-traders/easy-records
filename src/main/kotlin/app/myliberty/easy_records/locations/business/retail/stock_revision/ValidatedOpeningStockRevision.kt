package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.util.quantity.ExactQuantity
import java.math.BigDecimal
import java.util.UUID

data class ValidatedOpeningStockRevision(
    val openingStockId: UUID,
    val openingStockReferenceNumber: String,
    val locationProductId: UUID,
    val stockEntryBeingRevisedId: UUID,
    val previousUserProvidedQuantity: BigDecimal,
    val previousUnitId: UUID,
    val previousUnitCost: BigDecimal,
    val previousTotalCost: BigDecimal,
    val previousStorageQuantity: ExactQuantity,
    val replacementUserProvidedQuantity: BigDecimal,
    val replacementUnitId: UUID,
    val replacementUnitCost: BigDecimal,
    val replacementStorageUnitsPerUserProvidedUnit: Long,
    val replacementTotalCost: BigDecimal,
) {
    val replacementStorageQuantity: ExactQuantity =
        ExactQuantity.ofStorageFromUserProvided(
            replacementUserProvidedQuantity, replacementStorageUnitsPerUserProvidedUnit
        )
    val storageQuantityChange: ExactQuantity = replacementStorageQuantity - previousStorageQuantity
}
