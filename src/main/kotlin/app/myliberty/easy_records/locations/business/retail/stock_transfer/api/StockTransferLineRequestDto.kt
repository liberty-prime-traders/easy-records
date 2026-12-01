package app.myliberty.easy_records.locations.business.retail.stock_transfer.api

data class StockTransferLineRequestDto(
    val additions: List<StockTransferLineInsertDto> = emptyList(),
    val updates: List<StockTransferLineUpdateDto> = emptyList(),
    val removals: List<String> = emptyList(),
)
