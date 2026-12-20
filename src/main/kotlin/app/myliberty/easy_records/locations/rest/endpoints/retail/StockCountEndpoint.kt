package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.cross_tier.core.expense.request.StockCountExpenseBatchRequest
import app.myliberty.easy_records.cross_tier.core.expense.response.ExpenseSummaryResponse
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountApprovalDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountCreateDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountExpenseService
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountLineReasonSplitDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountLineReviewDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountLineSurplusCostDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountResponseDto
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountSearchParameters
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountSearchService
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountReviewService
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountService
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.util.enums.EsrPermissionNames
import app.myliberty.easy_records.util.paging.PageRequest
import app.myliberty.easy_records.util.paging.PageResponse
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/stock-counts")
class StockCountEndpoint(
    private val stockCountService: StockCountService,
    private val stockCountSearchService: StockCountSearchService,
    private val stockCountReviewService: StockCountReviewService,
    private val stockCountExpenseService: StockCountExpenseService
) {

    @PostMapping
    fun create(@RequestBody dto: StockCountCreateDto): StockCountResponseDto =
        stockCountService.create(dto)

    @PutMapping("{stockCountId}")
    fun updateDraft(
        @PathVariable stockCountId: UUID,
        @RequestBody dto: StockCountCreateDto
    ): StockCountResponseDto = stockCountService.updateDraft(stockCountId, dto)

    @PostMapping("{stockCountId}/start")
    fun start(@PathVariable stockCountId: UUID): StockCountResponseDto =
        stockCountService.start(stockCountId)

    @PostMapping("search")
    fun search(
        @RequestBody pageRequest: PageRequest<StockCountSearchParameters, String>
    ): PageResponse<StockCountResponseDto, String> = stockCountSearchService.search(pageRequest)

    @GetMapping("{stockCountId}")
    fun getById(@PathVariable stockCountId: UUID): StockCountResponseDto =
        stockCountService.getById(stockCountId)

    @PutMapping("{stockCountId}/lines/{stockCountLineId}")
    fun updateLine(
        @PathVariable stockCountId: UUID,
        @PathVariable stockCountLineId: UUID,
        @RequestBody dto: StockCountLineUpdateDto
    ): StockCountResponseDto = stockCountService.updateLine(stockCountId, stockCountLineId, dto)

    @PutMapping("{stockCountId}/blind")
    fun updateBlind(
        @PathVariable stockCountId: UUID,
        @RequestBody blind: Boolean
    ): StockCountResponseDto = stockCountService.updateBlind(stockCountId, blind)

    @PostMapping("{stockCountId}/close")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.CLOSE_STOCK_COUNT}')")
    fun close(@PathVariable stockCountId: UUID): StockCountResponseDto =
        stockCountService.close(stockCountId)

    @PostMapping("{stockCountId}/send-back")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REVIEW_STOCK_COUNT}')")
    fun sendBack(@PathVariable stockCountId: UUID): StockCountResponseDto =
        stockCountService.sendBack(stockCountId)

    @PostMapping("{stockCountId}/approve")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.CLOSE_STOCK_COUNT}')")
    fun approve(
        @PathVariable stockCountId: UUID,
        @RequestBody dto: StockCountApprovalDto
    ): StockCountResponseDto = stockCountReviewService.approve(stockCountId, dto)

    @PutMapping("{stockCountId}/lines/{stockCountLineId}/review")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REVIEW_STOCK_COUNT}')")
    fun decideLine(
        @PathVariable stockCountId: UUID,
        @PathVariable stockCountLineId: UUID,
        @RequestBody dto: StockCountLineReviewDto
    ): StockCountResponseDto = stockCountReviewService.decideLine(stockCountId, stockCountLineId, dto)

    @PostMapping("{stockCountId}/lines/{stockCountLineId}/reasons")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REVIEW_STOCK_COUNT}')")
    fun addReasonSplit(
        @PathVariable stockCountId: UUID,
        @PathVariable stockCountLineId: UUID,
        @RequestBody dto: StockCountLineReasonSplitDto
    ): StockCountResponseDto = stockCountReviewService.addReasonSplit(stockCountId, stockCountLineId, dto)

    @DeleteMapping("{stockCountId}/lines/{stockCountLineId}/reasons/{reasonId}")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REVIEW_STOCK_COUNT}')")
    fun deleteReasonSplit(
        @PathVariable stockCountId: UUID,
        @PathVariable stockCountLineId: UUID,
        @PathVariable reasonId: UUID
    ): StockCountResponseDto = stockCountReviewService.deleteReasonSplit(stockCountId, stockCountLineId, reasonId)

    @PutMapping("{stockCountId}/lines/{stockCountLineId}/reasons/{reasonId}/surplus-cost")
    @PreAuthorize("hasAuthority('${EsrPermissionNames.REVIEW_STOCK_COUNT}')")
    fun saveSurplusCost(
        @PathVariable stockCountId: UUID,
        @PathVariable stockCountLineId: UUID,
        @PathVariable reasonId: UUID,
        @RequestBody dto: StockCountLineSurplusCostDto
    ): StockCountResponseDto = stockCountReviewService.saveSurplusCost(stockCountId, stockCountLineId, reasonId, dto)

    @PostMapping("{stockCountId}/expenses")
    fun addExpense(
        @PathVariable stockCountId: UUID,
        @RequestBody request: StockCountExpenseBatchRequest
    ): List<ExpenseSummaryResponse> = stockCountExpenseService.create(stockCountId, request)

    @GetMapping("{stockCountId}/expenses")
    fun getExpenses(@PathVariable stockCountId: UUID): List<ExpenseSummaryResponse> =
        stockCountExpenseService.getByStockCount(stockCountId)
}
