package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.cross_tier.core.expense.ExpenseSourceType
import app.myliberty.easy_records.cross_tier.core.expense.model.ExpenseSubmission
import app.myliberty.easy_records.cross_tier.core.expense.model.SourceDocument
import app.myliberty.easy_records.cross_tier.core.expense.request.StockCountExpenseBatchRequest
import app.myliberty.easy_records.cross_tier.core.expense.response.ExpenseSummaryResponse
import app.myliberty.easy_records.locations.business.core.expense.ExpenseBatchRepository
import app.myliberty.easy_records.locations.business.core.expense.ExpenseRepository
import app.myliberty.easy_records.locations.business.core.expense.api.ExpenseService
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountExpenseEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountExpenseRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountRepository
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class StockCountExpenseService(
    private val stockCountRepository: StockCountRepository,
    private val stockCountExpenseRepository: StockCountExpenseRepository,
    private val expenseService: ExpenseService,
    private val expenseBatchRepository: ExpenseBatchRepository,
    private val expenseRepository: ExpenseRepository
) {

    fun create(request: StockCountExpenseBatchRequest): List<ExpenseSummaryResponse> =
        create(requireNotNull(getStockCountByReference(request.stockCountReference).id), request)

    fun create(
        stockCountId: UUID,
        request: StockCountExpenseBatchRequest
    ): List<ExpenseSummaryResponse> {
        val stockCount = getStockCount(stockCountId)
        val reference = stockCount.requiredReference()
        val summaries = expenseService.createForSourceDocument(
            SourceDocument(ExpenseSourceType.STOCK_COUNT, reference, stockCountId),
            ExpenseSubmission(request.expenseDate, request.rows.map { it.toRowCommand() })
        )
        linkExpenses(stockCount, reference)
        return summaries
    }

    @TransactionalOnLocationSchema(readOnly = true)
    fun getByStockCount(stockCountId: UUID): List<ExpenseSummaryResponse> {
        val stockCount = getStockCount(stockCountId)
        return expenseService.getBySource(ExpenseSourceType.STOCK_COUNT, stockCount.requiredReference())
    }

    private fun linkExpenses(stockCount: StockCountEntity, reference: String) {
        val batch = expenseBatchRepository.findBySourceTypeAndSourceReference(ExpenseSourceType.STOCK_COUNT, reference)
            ?: throw LibertyGenericException("Stock count expense batch $reference not found")
        val linkedExpenseIds = stockCountExpenseRepository.findByStockCountId(requireNotNull(stockCount.id))
            .map { it.expenseId }
            .toSet()
        expenseRepository.findByBatchId(requireNotNull(batch.id))
            .filterNot { requireNotNull(it.id) in linkedExpenseIds }
            .forEach { expense ->
                stockCountExpenseRepository.save(
                    StockCountExpenseEntity(requireNotNull(stockCount.id), requireNotNull(expense.id))
                )
            }
    }

    private fun getStockCount(stockCountId: UUID): StockCountEntity = stockCountRepository.findById(stockCountId)
        .orElseThrow { LibertyGenericException("Stock count $stockCountId not found") }

    private fun getStockCountByReference(reference: String): StockCountEntity =
        stockCountRepository.findByReferenceNumber(reference)
            ?: throw LibertyGenericException("Stock count $reference not found")
}
