package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferReceiptLineStockRequest


fun StockTransferDispatchEntity.toDomainDto() = StockTransferDispatchDomainDto(
    id = requiredId(),
    referenceNumber = requiredReference(),
    stockTransferOrderRef = stockTransferOrderRef,
    status = status,
    dispatchedById = dispatchedById,
    dispatchedAt = dispatchedAt,
    notes = notes,
    createdById = requiredCreatedById(),
    createdOn = requiredCreatedOn()
)

fun StockTransferDraftLineEntity.toDomainDto() = StockTransferDraftLineDomainDto(
    id = requiredId(),
    referenceNumber = requiredReference(),
    stockTransferDispatchId = stockTransferDispatchId,
    locationProductId = locationProductId,
    userProvidedQuantity = userProvidedQuantity,
    unitId = unitId,
    storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
    createdById = requiredCreatedById(),
    createdOn = requiredCreatedOn()
)

fun StockTransferDispatchLineEntity.toDomainDto() = StockTransferDispatchLineDomainDto(
    id = requiredId(),
    referenceNumber = requiredReference(),
    stockTransferDispatchId = stockTransferDispatchId,
    locationProductId = locationProductId,
    wholeLineUserProvidedQuantity = wholeLineUserProvidedQuantity,
    storageQuantityDispatched = storageQuantityDispatched,
    unitId = unitId,
    unitCost = unitCost,
    costDispatched = costDispatched,
    storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
    createdById = requiredCreatedById(),
    createdOn = requiredCreatedOn()
)

fun StockTransferReceiptEntity.toDomainDto() = StockTransferReceiptDomainDto(
    id = requiredId(),
    referenceNumber = requiredReference(),
    stockTransferOrderRef = stockTransferOrderRef,
    receivedById = receivedById,
    receivedAt = receivedAt,
    status = status,
    notes = notes,
    createdById = requiredCreatedById(),
    createdOn = requiredCreatedOn()
)

fun StockTransferReceiptLineEntity.toDomainDto() = StockTransferReceiptLineDomainDto(
    id = requiredId(),
    referenceNumber = requiredReference(),
    stockTransferReceiptId = stockTransferReceiptId,
    stockTransferDispatchLineRef = stockTransferDispatchLineRef,
    locationProductId = locationProductId,
    storageQuantityReceived = storageQuantityReceived,
    createdById = requiredCreatedById(),
    createdOn = requiredCreatedOn()
)

fun StockTransferDispatchLineEntity.toReceiptLineStockRequest() = StockTransferReceiptLineStockRequest(
    dispatchLineReferenceNumber = requiredReference(),
    orgProductId = orgProductId,
    wholeLineUserProvidedQuantity = wholeLineUserProvidedQuantity,
    storageQuantityDispatched = storageQuantityDispatched,
    costDispatched = costDispatched,
    unitId = unitId,
    storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit
)
