package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountRepository
import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import app.myliberty.easy_records.util.queries.KeysetSearchCursor
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service

@Service
@TransactionalOnLocationSchema(readOnly = true)
class StockCountSearchService(
    private val stockCountRepository: StockCountRepository,
    private val stockCountService: StockCountService
) {

    fun search(
        pageRequest: PageRequest<StockCountSearchParameters, String>
    ): PageResponse<StockCountResponseDto, String> {
        StockCountSearchValidator.guardValidParameters(pageRequest.parameters)
        StockCountSearchValidator.guardValidPageSize(pageRequest.requestedSize)

        val cursor = KeysetSearchCursor.decode(pageRequest.previousCursor)
        val matchingCounts = stockCountRepository.findAll(
            Sort.by(
                Sort.Order.desc("createdOn"),
                Sort.Order.desc("id")
            )
        ).asSequence()
            .filter { stockCount ->
                pageRequest.parameters.fromDate == null ||
                    !stockCount.countDate.isBefore(pageRequest.parameters.fromDate)
            }
            .filter { stockCount ->
                pageRequest.parameters.toDate == null ||
                    !stockCount.countDate.isAfter(pageRequest.parameters.toDate)
            }
            .filter { stockCount ->
                pageRequest.parameters.statuses.isEmpty() ||
                    stockCount.status in pageRequest.parameters.statuses
            }
            .filter { stockCount ->
                cursor == null || isAfterCursor(stockCount, cursor)
            }
            .toList()

        val hasMore = matchingCounts.size > pageRequest.requestedSize
        val pageRows = if (hasMore) matchingCounts.take(pageRequest.requestedSize) else matchingCounts
        val currentCursor = pageRows.lastOrNull()
            ?.let { stockCount ->
                KeysetSearchCursor(
                    stockCount.requiredCreatedOn(),
                    requireNotNull(stockCount.id)
                ).encode()
            }
            ?: pageRequest.previousCursor

        return PageResponse(
            currentCursor = currentCursor,
            hasMore = hasMore,
            contents = pageRows.map(stockCountService::toResponse)
        )
    }

    private fun isAfterCursor(
        stockCount: StockCountEntity,
        cursor: KeysetSearchCursor
    ): Boolean {
        val createdOn = stockCount.requiredCreatedOn()
        val id = requireNotNull(stockCount.id)
        return createdOn < cursor.createdOn || (createdOn == cursor.createdOn && id < cursor.id)
    }
}
