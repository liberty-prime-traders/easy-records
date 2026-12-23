package app.myliberty.easy_records.locations.business.core.expense.api

import app.myliberty.easy_records.support.WithDefaultOrganizationSession
import app.myliberty.easy_records.cross_tier.core.expense.ExpenseSourceType
import app.myliberty.easy_records.cross_tier.core.expense.model.ExpenseRowCommand
import app.myliberty.easy_records.cross_tier.core.expense.model.ExpenseSubmission
import app.myliberty.easy_records.cross_tier.core.expense.model.SourceDocument
import app.myliberty.easy_records.cross_tier.core.expense.operation.ExpenseOperations
import app.myliberty.easy_records.cross_tier.core.expense.operation.ExpenseOperationsFactory
import app.myliberty.easy_records.cross_tier.core.expense.operation.ExpensePaymentOperations
import app.myliberty.easy_records.cross_tier.core.expense.operation.ExpenseReadOperations
import app.myliberty.easy_records.cross_tier.core.expense.operation.ExpenseReissueOperations
import app.myliberty.easy_records.cross_tier.core.expense.operation.TierExpenseOperations
import app.myliberty.easy_records.cross_tier.core.expense.request.PurchaseExpenseBatchRequest
import app.myliberty.easy_records.cross_tier.core.expense.request.PurchaseExpenseRowRequest
import app.myliberty.easy_records.cross_tier.core.expense.request.RequiredPayeeExpenseRowRequest
import app.myliberty.easy_records.cross_tier.core.expense.request.SaleExpenseBatchRequest
import app.myliberty.easy_records.locations.business.core.expense.ExpenseBatchRepository
import app.myliberty.easy_records.locations.business.core.expense.ExpenseRepository
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleHeaderDto
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.organizations.business.core.expense_type.api.ExpenseTypeService
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.enums.PaymentStatus
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@WithDefaultOrganizationSession
class ExpenseServiceTest {

    private val expenseOperations = mock(ExpenseOperations::class.java)
    private val expensePaymentOperations = mock(ExpensePaymentOperations::class.java)
    private val locationExpenseTier = mock(LocationExpenseTier::class.java)
    private val purchaseDataFetcher = mock(PurchaseDataFetcher::class.java)
    private val saleDataFetcher = mock(SaleDataFetcher::class.java)

    private val expenseOperationsFactory = mock(ExpenseOperationsFactory::class.java).also {
        `when`(it.operationsFor(locationExpenseTier)).thenReturn(TierExpenseOperations(expenseOperations, expensePaymentOperations, mock(ExpenseReadOperations::class.java), mock(ExpenseReissueOperations::class.java)))
    }

    private val expenseService = ExpenseService(
        expenseOperationsFactory, locationExpenseTier, mock(ExpenseTypeService::class.java), purchaseDataFetcher, saleDataFetcher,
        mock(ExpenseBatchRepository::class.java), mock(ExpenseRepository::class.java)
    )

    private val expenseDate = LocalDate.of(2026, 3, 10)
    private val expenseTypeId = UUID.randomUUID()
    private val explicitPayeeContactId = UUID.randomUUID()
    private val supplierId = UUID.randomUUID()

    @Test
    fun `a draft purchase cannot carry expenses`() {
        stubPurchase(PurchaseStatus.DRAFT)

        assertThrows(LibertyGenericException::class.java) { expenseService.createForPurchase(purchaseRequest()) }

        verifyNoInteractions(expenseOperations)
    }

    @Test
    fun `a cancelled purchase can still carry expenses and the supplier is the default payee`() {
        val purchaseId = stubPurchase(PurchaseStatus.CANCELED)
        val expectedCommands = listOf(
            ExpenseRowCommand(expenseTypeId, supplierId, BigDecimal("10.00"), null, null, null),
            ExpenseRowCommand(expenseTypeId, explicitPayeeContactId, BigDecimal("1.00"), null, null, null)
        )
        `when`(
            expenseOperations.createForSourceDocument(
            SourceDocument(ExpenseSourceType.PURCHASE, "PRCH01", purchaseId), ExpenseSubmission(expenseDate, expectedCommands)
        )
        ).thenReturn(emptyList())

        expenseService.createForPurchase(purchaseRequest())

        verify(expenseOperations).createForSourceDocument(
            SourceDocument(ExpenseSourceType.PURCHASE, "PRCH01", purchaseId), ExpenseSubmission(expenseDate, expectedCommands)
        )
    }

    @Test
    fun `a draft or discarded sale cannot carry expenses but a voided one can`() {
        stubSale(SaleStatus.DRAFT)
        assertThrows(LibertyGenericException::class.java) { expenseService.createForSale(saleRequest()) }

        stubSale(SaleStatus.DISCARDED)
        assertThrows(LibertyGenericException::class.java) { expenseService.createForSale(saleRequest()) }
        verifyNoInteractions(expenseOperations)

        val saleId = stubSale(SaleStatus.VOIDED)
        val expectedCommands = listOf(ExpenseRowCommand(expenseTypeId, explicitPayeeContactId, BigDecimal("10.00"), null, null, null))
        `when`(
            expenseOperations.createForSourceDocument(
            SourceDocument(ExpenseSourceType.SALE, "SALE01", saleId), ExpenseSubmission(expenseDate, expectedCommands)
        )
        ).thenReturn(emptyList())

        expenseService.createForSale(saleRequest())

        verify(expenseOperations).createForSourceDocument(
            SourceDocument(ExpenseSourceType.SALE, "SALE01", saleId), ExpenseSubmission(expenseDate, expectedCommands)
        )
    }

    private fun stubPurchase(status: PurchaseStatus): UUID {
        val purchaseId = UUID.randomUUID()
        `when`(purchaseDataFetcher.findPurchaseInfoByReferenceNumber("PRCH01")).thenReturn(
            PurchaseDataFetcher.PurchaseInfo(purchaseId, "PRCH01", supplierId, status, PaymentStatus.UNPAID)
        )
        return purchaseId
    }

    private fun stubSale(status: SaleStatus): UUID {
        val saleId = UUID.randomUUID()
        `when`(saleDataFetcher.getSaleHeaderByReferenceNumber("SALE01")).thenReturn(
            SaleHeaderDto(saleId, "SALE01", 0, status, UUID.randomUUID(), null, null, null)
        )
        return saleId
    }

    private fun purchaseRequest() = PurchaseExpenseBatchRequest(
        "PRCH01", expenseDate,
        listOf(
            PurchaseExpenseRowRequest(expenseTypeId = expenseTypeId, amount = PositiveMoney.of(BigDecimal.TEN)),
            PurchaseExpenseRowRequest(payeeContactId = explicitPayeeContactId, expenseTypeId = expenseTypeId, amount = PositiveMoney.of(BigDecimal.ONE))
        )
    )

    private fun saleRequest() = SaleExpenseBatchRequest(
        "SALE01", expenseDate,
        listOf(RequiredPayeeExpenseRowRequest(payeeContactId = explicitPayeeContactId, expenseTypeId = expenseTypeId, amount = PositiveMoney.of(BigDecimal.TEN)))
    )
}
