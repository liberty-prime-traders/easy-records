package app.myliberty.easy_records.locations.business.retail.stock_count.api

import java.time.LocalDate

data class StockCountSearchParameters(
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    val statuses: Set<StockCountStatus> = emptySet()
)
