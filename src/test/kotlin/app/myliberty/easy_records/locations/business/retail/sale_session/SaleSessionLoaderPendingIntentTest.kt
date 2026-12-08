package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleHeaderDto
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.SaleAdjustmentFetcher
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentFetcher
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentSnapshot
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentStatus
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.DateTimes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionLoaderPendingIntentTest {

    private val sessionId = UUID.randomUUID()
    private val saleId = UUID.randomUUID()
    private val contactId = UUID.randomUUID()
    private val saleDataFetcher = mock(SaleDataFetcher::class.java)
    private val salePaymentFetcher = mock(SalePaymentFetcher::class.java)
    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java)
    private val domainToSessionMapper = mock(DomainToSessionMapper::class.java)
    private val saleSessionStockOverlay = mock(SaleSessionStockOverlay::class.java) { it.getArgument<SaleSession>(0) }

    private val saleSessionLoader = SaleSessionLoader(
        saleDataFetcher = saleDataFetcher,
        saleAdjustmentFetcher = mock(SaleAdjustmentFetcher::class.java),
        salePaymentFetcher = salePaymentFetcher,
        salePaymentIntentService = salePaymentIntentService,
        domainToSessionMapper = domainToSessionMapper,
        saleSessionStockOverlay = saleSessionStockOverlay,
    )

    @Test
    fun `a pending intent comes back as a staged payment under the key it was written with`() {
        val pendingIntent = pendingIntent()
        givenSaleWithPendingIntents(listOf(pendingIntent))

        val loadedSession = saleSessionLoader.loadFromSale(sessionId, saleId)

        val stagedPayment = loadedSession.salePayments.single()
        assertEquals(pendingIntent.sessionPaymentKey, stagedPayment.identity.key())
        assertNull(stagedPayment.identity.id)
        assertEquals(pendingIntent.paymentMethodId, stagedPayment.paymentMethodId)
        assertEquals(pendingIntent.amount, stagedPayment.amount)
        assertEquals(pendingIntent.reference, stagedPayment.reference)
        assertEquals(pendingIntent.paymentDate, stagedPayment.paymentDate)
    }

    @Test
    fun `a sale with no pending intents loads no staged payments`() {
        givenSaleWithPendingIntents(emptyList())

        assertEquals(emptyList<Any>(), saleSessionLoader.loadFromSale(sessionId, saleId).salePayments)
    }

    private fun givenSaleWithPendingIntents(pendingIntents: List<SalePaymentIntentSnapshot>) {
        val saleHeaderDto = SaleHeaderDto(saleId, "SALE0001", 1L, SaleStatus.DRAFT, contactId, null, null, null)
        `when`(saleDataFetcher.getSaleHeader(saleId)).thenReturn(saleHeaderDto)
        `when`(saleDataFetcher.getSaleLines(saleId)).thenReturn(emptyList())
        `when`(salePaymentFetcher.getPaymentSnapshots(saleId)).thenReturn(emptyList())
        `when`(domainToSessionMapper.toSaleSessionHeader(saleHeaderDto))
            .thenReturn(SaleSessionHeader(null, contactId, null, null, null))
        `when`(salePaymentIntentService.listPendingForSale(saleId)).thenReturn(pendingIntents)
    }

    private fun pendingIntent() = SalePaymentIntentSnapshot(
        id = UUID.randomUUID(),
        referenceNumber = "SLPIN0001",
        saleId = saleId,
        sessionRef = 9L,
        sessionPaymentKey = UUID.randomUUID(),
        status = SalePaymentIntentStatus.PENDING,
        paymentMethodId = UUID.randomUUID(),
        amount = BigDecimal("30.00"),
        reference = "till 4",
        paymentDate = DateTimes.Offset.Now.organization(),
        salePaymentId = null,
        cancelReason = null,
        createdById = UUID.randomUUID(),
        createdOn = DateTimes.Offset.Now.organization(),
    )
}
