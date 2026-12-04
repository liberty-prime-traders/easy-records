package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import java.util.UUID

data class OpeningStockDeclarationDto(
    val id: UUID,
    val referenceNumber: String,
    val locationProductId: UUID,
)
