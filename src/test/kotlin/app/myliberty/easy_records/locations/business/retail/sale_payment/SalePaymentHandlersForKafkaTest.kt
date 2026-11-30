package app.myliberty.easy_records.locations.business.retail.sale_payment

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleDataFetcher
import app.myliberty.easy_records.messaging.kafka.transaction.events.SalePaymentRecordedEvent
import app.myliberty.easy_records.messaging.kafka.transaction.events.SalePaymentVoidedEvent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.springframework.context.ApplicationEventPublisher
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class SalePaymentHandlersForKafkaTest {

    private val eventPublisher = mock(ApplicationEventPublisher::class.java)
    private val saleDataFetcher = mock(SaleDataFetcher::class.java)
    private val salePaymentRepository = mock(SalePaymentRepository::class.java)
    private val salePaymentVoidRepository = mock(SalePaymentVoidRepository::class.java)
    private val salePaymentHandlerForKafka = SalePaymentHandlerForKafka(saleDataFetcher, salePaymentRepository, eventPublisher)
    private val salePaymentVoidHandlerForKafka = SalePaymentVoidHandlerForKafka(
        saleDataFetcher, salePaymentRepository, salePaymentVoidRepository, eventPublisher
    )
    private val saleId = UUID.randomUUID()
    private val contactId = UUID.randomUUID()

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
    fun `a recorded payment is posted to the account copied when it was recorded`() {
        salePaymentHandlerForKafka.publish(saleId, contactId, listOf(payment("001.099")))

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SalePaymentRecordedEvent
        assertEquals("001.099", publishedEvent.payments.single().paymentMethodAccountCode)
    }

    @Test
    fun `a payment void is posted to the account copied when the payment was recorded`() {
        val voidedSalePayment = VoidedSalePayment(payment("001.099"), voidOf())
        salePaymentVoidHandlerForKafka.publish(contactId, listOf(voidedSalePayment))

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SalePaymentVoidedEvent
        assertEquals("001.099", publishedEvent.paymentMethodAccountCode)
    }

    @Test
    fun `a reissue of a sale with payments publishes them again`() {
        `when`(saleDataFetcher.getSaleContactId(saleId)).thenReturn(contactId)
        `when`(salePaymentRepository.findBySaleId(saleId)).thenReturn(listOf(payment("001.099")))

        salePaymentHandlerForKafka.reissue(saleId)

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SalePaymentRecordedEvent
        assertEquals(contactId, publishedEvent.contactId)
        assertEquals("001.099", publishedEvent.payments.single().paymentMethodAccountCode)
    }

    @Test
    fun `a reissue of a sale without payments publishes nothing`() {
        `when`(saleDataFetcher.getSaleContactId(saleId)).thenReturn(contactId)
        `when`(salePaymentRepository.findBySaleId(saleId)).thenReturn(emptyList())

        salePaymentHandlerForKafka.reissue(saleId)

        assertTrue(mockingDetails(eventPublisher).invocations.isEmpty())
    }

    @Test
    fun `a void reissue publishes only the payments that were voided`() {
        val voidedPayment = payment("001.099")
        val keptPayment = payment("001.100")
        `when`(saleDataFetcher.getSaleContactId(saleId)).thenReturn(contactId)
        `when`(salePaymentRepository.findBySaleId(saleId)).thenReturn(listOf(voidedPayment, keptPayment))
        val voidEntity = SalePaymentVoidEntity(voidedPayment.id!!, "wrong method").apply { createdOn = OffsetDateTime.now() }
        `when`(salePaymentVoidRepository.findBySalePaymentIdIn(listOf(voidedPayment.id!!, keptPayment.id!!)))
            .thenReturn(listOf(voidEntity))

        salePaymentVoidHandlerForKafka.reissue(saleId)

        val publishedEvent = mockingDetails(eventPublisher).invocations.single().arguments[0] as SalePaymentVoidedEvent
        assertEquals("001.099", publishedEvent.paymentMethodAccountCode)
    }

    @Test
    fun `a void reissue of a sale without payments publishes nothing`() {
        `when`(salePaymentRepository.findBySaleId(saleId)).thenReturn(emptyList())

        salePaymentVoidHandlerForKafka.reissue(saleId)

        assertTrue(mockingDetails(eventPublisher).invocations.isEmpty())
    }

    private fun payment(paymentMethodAccountCode: String) = SalePaymentEntity(
        saleId = saleId,
        paymentMethodId = UUID.randomUUID(),
        paymentMethodAccountCode = paymentMethodAccountCode,
        amount = BigDecimal("25.0000"),
        paymentDate = OffsetDateTime.now()
    ).apply {
        id = UUID.randomUUID()
        referenceNumber = "SPAY01"
    }

    private fun voidOf() = SalePaymentVoidEntity(UUID.randomUUID(), "wrong method").apply {
        id = UUID.randomUUID()
        createdOn = OffsetDateTime.now()
    }
}
