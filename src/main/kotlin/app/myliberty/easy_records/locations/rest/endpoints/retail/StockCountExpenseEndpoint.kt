package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.cross_tier.core.expense.request.StockCountExpenseBatchRequest
import app.myliberty.easy_records.cross_tier.core.expense.response.ExpenseSummaryResponse
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountExpenseService
import app.myliberty.easy_records.util.annotations.RequiresModule
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

// Shares the core ExpenseEndpoint base path so the contextual expense form posts every source to one place.
@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/expenses")
class StockCountExpenseEndpoint(private val stockCountExpenseService: StockCountExpenseService) {

    @PostMapping("stock-count")
    fun createForStockCount(
        @RequestBody stockCountExpenseBatchRequest: StockCountExpenseBatchRequest
    ): List<ExpenseSummaryResponse> = stockCountExpenseService.create(stockCountExpenseBatchRequest)
}
