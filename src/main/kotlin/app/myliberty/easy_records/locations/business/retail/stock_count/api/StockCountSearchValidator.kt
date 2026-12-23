package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.util.queries.SearchGuards

object StockCountSearchValidator {

    fun guardValidParameters(searchParameters: StockCountSearchParameters) {
        SearchGuards.guardRangeOrder(
            searchParameters.fromDate,
            searchParameters.toDate,
            "fromDate must not be after toDate"
        ) { from, to -> from.isAfter(to) }
    }

    fun guardValidPageSize(requestedSize: Int) {
        SearchGuards.guardPageSize(requestedSize, MIN_PAGE_SIZE, MAX_PAGE_SIZE)
    }

    private const val MIN_PAGE_SIZE = 1
    private const val MAX_PAGE_SIZE = 200
}
