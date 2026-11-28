package app.myliberty.easy_records.locations.business.retail.supplier_payment

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.delivery.api.PurchaseDeliveryDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseUpdater
import app.myliberty.easy_records.locations.business.retail.purchase.api.payment.PurchasePaymentCeilingService
import app.myliberty.easy_records.locations.business.retail.purchase.api.payment.PurchasePaymentCeilingService.PaymentCeiling
import app.myliberty.easy_records.locations.business.retail.supplier_payment.api.PurchasePaymentStatusService
import app.myliberty.easy_records.locations.business.retail.supplier_payment.api.SupplierPaymentCreateDto
import app.myliberty.easy_records.locations.business.retail.supplier_payment.api.SupplierPaymentService
import app.myliberty.easy_records.locations.business.retail.supplier_payment.api.SupplierPaymentVoidCreateDto
import app.myliberty.easy_records.organizations.business.core.fiscal_period.api.FiscalPeriodService
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.enums.PaymentStatus
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class SupplierPaymentRulesTest {

    private val purchaseId = UUID.randomUUID()
    private val deliveryId = UUID.randomUUID()
    private val paymentMethodId = UUID.randomUUID()

    private val supplierPaymentRepository = mock(SupplierPaymentRepository::class.java)
    private val supplierPaymentVoidRepository = mock(SupplierPaymentVoidRepository::class.java)
    private val paymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java)
    private val purchasePaymentCeilingService = mock(PurchasePaymentCeilingService::class.java)
    private val paymentsCalculatorService = mock(PaymentsCalculatorService::class.java)
    private val purchaseDeliveryDataFetcher = mock(PurchaseDeliveryDataFetcher::class.java)
    private val purchaseDataFetcher = mock(PurchaseDataFetcher::class.java)
    private val purchaseUpdater = mock(PurchaseUpdater::class.java)
    private val supplierPaymentVoidMapper = mock(SupplierPaymentVoidMapper::class.java)
    private val supplierPaymentVoidHandlerForKafka = mock(SupplierPaymentVoidHandlerForKafka::class.java)
    private val assembler = mock(SupplierPaymentAssembler::class.java)
    private val fiscalPeriodService = mock(FiscalPeriodService::class.java)
    private val purchasePaymentStatusService =
        PurchasePaymentStatusService(purchasePaymentCeilingService, purchaseUpdater, paymentsCalculatorService)

    private val supplierPaymentService = SupplierPaymentService(
        supplierPaymentRepository,
        supplierPaymentVoidRepository,
        mock(SupplierPaymentMapper::class.java),
        supplierPaymentVoidMapper,
        purchaseDataFetcher,
        purchaseUpdater,
        paymentMethodDataFetcher,
        mock(SupplierPaymentHandlerForKafka::class.java),
        supplierPaymentVoidHandlerForKafka,
        assembler,
        purchasePaymentCeilingService,
        purchasePaymentStatusService,
        paymentsCalculatorService,
        purchaseDeliveryDataFetcher,
        fiscalPeriodService
    )

    @BeforeEach
    fun setUp() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
        `when`(paymentMethodDataFetcher.findAccountCodesByIds(setOf(paymentMethodId)))
            .thenReturn(mapOf(paymentMethodId to "CASH"))
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun deliveryLevelPayment(amount: String) = SupplierPaymentCreateDto(
        purchaseId = purchaseId,
        deliveryId = deliveryId,
        paymentMethodId = paymentMethodId,
        amount = PositiveMoney.of(BigDecimal(amount)),
        paymentDate = OffsetDateTime.of(2026, 3, 1, 10, 0, 0, 0, ZoneOffset.UTC),
        notes = null
    )

    private fun recordedPayment(): SupplierPaymentEntity = SupplierPaymentEntity(
        purchaseId = purchaseId,
        paymentMethodId = paymentMethodId,
        paymentMethodAccountCode = "CASH",
        amount = BigDecimal("80.00"),
        paymentDate = OffsetDateTime.of(2026, 3, 1, 10, 0, 0, 0, ZoneOffset.UTC)
    ).also {
        it.id = UUID.randomUUID()
        it.referenceNumber = "SP000001"
    }

    @Test
    fun `a delivery payment above what is left on that delivery is refused with the remaining balance`() {
        `when`(purchaseDeliveryDataFetcher.calculateSingleDeliveryTotal(deliveryId)).thenReturn(BigDecimal("50.00"))
        `when`(paymentsCalculatorService.calculatePaidAmountForDelivery(deliveryId)).thenReturn(BigDecimal("20.00"))
        val paymentCeiling = PaymentCeiling(BigDecimal("80.00"), false, BigDecimal("50.00"), BigDecimal("80.00"))

        val exception = assertThrows<LibertyGenericException> {
            supplierPaymentService.recordPaymentsForLockedPurchases(
                listOf(deliveryLevelPayment("30.01")),
                mapOf(purchaseId to paymentCeiling),
                mapOf(purchaseId to BigDecimal("20.00")),
                emptyMap()
            )
        }

        assertEquals("Payment of KES 30.01 would exceed the remaining delivery balance of KES 30.00", exception.message)
        verifyNoInteractions(supplierPaymentRepository)
    }

    @Test
    fun `voiding a payment that does not exist is refused before anything is locked`() {
        val unknownPaymentId = UUID.randomUUID()
        `when`(supplierPaymentRepository.findById(unknownPaymentId)).thenReturn(Optional.empty())

        assertThrows<UpdatingNonExistingRecordException> {
            supplierPaymentService.voidPayment(SupplierPaymentVoidCreateDto(unknownPaymentId, "Wrong supplier"))
        }

        verify(purchaseDataFetcher, never()).lockPurchase(purchaseId)
    }

    @Test
    fun `voiding a payment twice is refused naming the payment and no second void is saved`() {
        val payment = recordedPayment()
        `when`(supplierPaymentRepository.findById(payment.id!!)).thenReturn(Optional.of(payment))
        `when`(supplierPaymentVoidRepository.existsBySupplierPaymentId(payment.id!!)).thenReturn(true)

        val exception = assertThrows<LibertyGenericException> {
            supplierPaymentService.voidPayment(SupplierPaymentVoidCreateDto(payment.id!!, "Second attempt"))
        }

        assertEquals("Payment SP000001 has already been voided", exception.message)
        verify(supplierPaymentVoidRepository, never()).save(anyNonNull())
    }

    @Test
    fun `a payment dated in a period that is not open is refused and nothing is saved`() {
        `when`(fiscalPeriodService.requireOpenForDate(anyNonNull()))
            .thenThrow(LibertyGenericException("No open fiscal period for date 2026-03-01"))
        val paymentCeiling = PaymentCeiling(BigDecimal("80.00"), false, BigDecimal.ZERO, BigDecimal("80.00"))

        val exception = assertThrows<LibertyGenericException> {
            supplierPaymentService.recordPaymentsForLockedPurchases(
                listOf(deliveryLevelPayment("10.00").copy(deliveryId = null)),
                mapOf(purchaseId to paymentCeiling),
                mapOf(purchaseId to BigDecimal.ZERO),
                emptyMap()
            )
        }

        assertEquals("No open fiscal period for date 2026-03-01", exception.message)
        verifyNoInteractions(supplierPaymentRepository)
    }

    @Test
    fun `voiding a payment locks its purchase, saves the void, reopens the status and publishes the void`() {
        val payment = recordedPayment()
        val savedVoid = SupplierPaymentVoidEntity(payment.id!!, "Paid the wrong supplier").apply { id = UUID.randomUUID() }
        val voidRequest = SupplierPaymentVoidCreateDto(payment.id!!, "Paid the wrong supplier")
        `when`(supplierPaymentRepository.findById(payment.id!!)).thenReturn(Optional.of(payment))
        `when`(paymentsCalculatorService.calculatePaidAmountForPurchase(purchaseId)).thenReturn(BigDecimal("80.00"))
        `when`(supplierPaymentVoidMapper.toEntity(voidRequest)).thenReturn(savedVoid)
        `when`(purchasePaymentCeilingService.computeCeiling(purchaseId))
            .thenReturn(PaymentCeiling(BigDecimal("80.00"), true, BigDecimal("80.00"), BigDecimal("80.00")))
        val supplierId = UUID.randomUUID()
        `when`(purchaseDataFetcher.getSupplierId(purchaseId)).thenReturn(supplierId)

        supplierPaymentService.voidPayment(voidRequest)

        verify(purchaseDataFetcher).lockPurchase(purchaseId)
        verify(supplierPaymentVoidRepository).save(savedVoid)
        verify(purchaseUpdater).updatePaymentStatus(purchaseId, PaymentStatus.UNPAID)
        verify(supplierPaymentVoidHandlerForKafka).publish(savedVoid, payment, supplierId)
        verify(assembler).buildResponse(payment, savedVoid, PaymentStatus.UNPAID)
    }

    @Test
    fun `nothing paid is unpaid whatever the ceiling`() {
        assertEquals(PaymentStatus.UNPAID, resolve("0.00", "80.00"))
    }

    @Test
    fun `paying less than the ceiling is partly settled`() {
        assertEquals(PaymentStatus.PARTIALLY_SETTLED, resolve("79.99", "80.00"))
    }

    @Test
    fun `paying exactly the ceiling is fully settled even when written with different scales`() {
        assertEquals(PaymentStatus.FULLY_SETTLED, resolve("80", "80.0000"))
    }

    @Test
    fun `paying more than the ceiling is overpaid`() {
        assertEquals(PaymentStatus.OVERPAID, resolve("80.01", "80.00"))
    }

    private fun resolve(paid: String, ceiling: String): PaymentStatus =
        purchasePaymentStatusService.resolvePaymentStatus(
            BigDecimal(paid),
            PaymentCeiling(BigDecimal(ceiling), false, BigDecimal.ZERO, BigDecimal(ceiling))
        )
}
