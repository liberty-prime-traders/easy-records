package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.time.LocalDate

data class StockCountCreateDto(
    val countDate: LocalDate,
    val blind: Boolean = true
)
