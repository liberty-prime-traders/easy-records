package app.myliberty.easy_records.locations.business.retail.supplier_payment

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.delivery.DeliveryHandlerForPurchase
import app.myliberty.easy_records.locations.business.retail.purchase.api.delivery.PurchaseDeliveryContext
import app.myliberty.easy_records.messaging.kafka.transaction.events.SupplierPaymentRecordedEvent
import app.myliberty.easy_records.messaging.kafka.transaction.events.SupplierPaymentVoidedEvent
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class SupplierPaymentReissueTest {

    private val purchaseId = UUID.randomUUID()
    private val supplierId = UUID.randomUUID()
    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val supplierPaymentRepository = mock(SupplierPaymentRepository::class.java)
    private val supplierPaymentVoidRepository = mock(SupplierPaymentVoidRepository::class.java)
    private val deliveryHandlerForPurchase = mock(DeliveryHandlerForPurchase::class.java)
    private val purchaseDataFetcher = mock(PurchaseDataFetcher::class.java)

    private val supplierPaymentHandlerForKafka =
        SupplierPaymentHandlerForKafka(supplierPaymentRepository, deliveryHandlerForPurchase, eventPublisher)
    private val supplierPaymentVoidHandlerForKafka = SupplierPaymentVoidHandlerForKafka(
        supplierPaymentRepository, supplierPaymentVoidRepository, purchaseDataFetcher, eventPublisher
    )

    @BeforeEach
    fun setSession() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `reissuing a payment publishes its event for the supplier of its purchase`() {
        val payment = payment()
        `when`(supplierPaymentRepository.findById(payment.id!!)).thenReturn(Optional.of(payment))
        `when`(deliveryHandlerForPurchase.getDeliveryContext(purchaseId))
            .thenReturn(PurchaseDeliveryContext(purchaseId, "PO000001", supplierId, emptyMap()))

        supplierPaymentHandlerForKafka.reissue(payment.id!!)

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SupplierPaymentRecordedEvent
        assertEquals(supplierId, publishedEvent.supplierId)
        assertEquals("SP000001", publishedEvent.paymentReferenceNumber)
        assertEquals(payment.id, publishedEvent.paymentId)
    }

    @Test
    fun `reissuing a payment that does not exist is refused and nothing is published`() {
        val unknownPaymentId = UUID.randomUUID()
        `when`(supplierPaymentRepository.findById(unknownPaymentId)).thenReturn(Optional.empty())

        val exception = assertThrows<LibertyGenericException> { supplierPaymentHandlerForKafka.reissue(unknownPaymentId) }

        assertEquals("Payment $unknownPaymentId not found", exception.message)
        assertEquals(0, mockingDetails(eventPublisher).invocations.size)
    }

    @Test
    fun `reissuing a void publishes it with the payment it voids and that purchase's supplier`() {
        val payment = payment()
        val paymentVoid = SupplierPaymentVoidEntity(payment.id!!, "wrong supplier").apply {
            id = UUID.randomUUID()
            createdOn = OffsetDateTime.now()
        }
        `when`(supplierPaymentVoidRepository.getReferenceById(paymentVoid.id!!)).thenReturn(paymentVoid)
        `when`(supplierPaymentRepository.getReferenceById(payment.id!!)).thenReturn(payment)
        `when`(purchaseDataFetcher.getSupplierId(purchaseId)).thenReturn(supplierId)

        supplierPaymentVoidHandlerForKafka.reissue(paymentVoid.id!!)

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SupplierPaymentVoidedEvent
        assertEquals(supplierId, publishedEvent.supplierId)
        assertEquals(paymentVoid.id, publishedEvent.voidId)
        assertEquals("SP000001", publishedEvent.paymentReferenceNumber)
    }

    private fun payment() = SupplierPaymentEntity(
        purchaseId = purchaseId,
        paymentMethodId = UUID.randomUUID(),
        paymentMethodAccountCode = "001.001.001",
        amount = BigDecimal("25.0000"),
        paymentDate = OffsetDateTime.now()
    ).apply {
        id = UUID.randomUUID()
        referenceNumber = "SP000001"
    }
}
