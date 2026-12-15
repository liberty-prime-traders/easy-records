package app.myliberty.easy_records.locations.business.retail.sale_session.payment

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.util.business.PositiveMoney
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class SessionPaymentAdderTest {

    private val paymentMethodDataFetcher: PaymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java)
    private val salePaymentService: SalePaymentService = mock(SalePaymentService::class.java)
    private val stagedPaymentPoster: StagedPaymentPoster = mock(StagedPaymentPoster::class.java)
    private val sessionPaymentAdder = SessionPaymentAdder(
        salePaymentService = salePaymentService,
        salePaymentIntentService = mock(SalePaymentIntentService::class.java),
        saleActivityRecorder = mock(SaleActivityRecorder::class.java),
        sessionPaymentActivityRecorder = mock(SessionPaymentActivityRecorder::class.java),
        stagedPaymentPoster = stagedPaymentPoster,
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
        paymentMethodDataFetcher = paymentMethodDataFetcher,
    )

    @Test
    fun `a payment method not accepted at point of sale is refused before any payment is posted or staged`() {
        val paymentMethodId = UUID.randomUUID()
        `when`(paymentMethodDataFetcher.isAcceptedAtPointOfSale(paymentMethodId)).thenReturn(false)
        `when`(paymentMethodDataFetcher.getNamesById()).thenReturn(mapOf(paymentMethodId to "Till"))
        val paymentAddDto = SaleSessionPaymentAddDto(
            paymentMethodId = paymentMethodId,
            amount = PositiveMoney.of(BigDecimal("10.00")),
        )

        val thrown = assertThrows(SaleFailure::class.java) {
            sessionPaymentAdder.add(draftSession(), paymentAddDto)
        }

        assertEquals(SaleFailureCode.Payment.PAYMENT_METHOD_NOT_ACCEPTED_AT_POINT_OF_SALE, thrown.code)
        assertEquals("Till is not accepted at Point of Sale", thrown.message)
        verifyNoInteractions(stagedPaymentPoster, salePaymentService)
    }

    private fun draftSession() = SaleSession(
        sessionId = UUID.randomUUID(),
        locationId = UUID.randomUUID(),
        saleId = null,
        saleVersion = null,
        productsVersion = 0L,
        productsReservedAtVersion = 0L,
        originalStatus = SaleStatus.DRAFT,
        createdById = UUID.randomUUID(),
        createdAt = OffsetDateTime.now(),
        lastUpdatedAt = OffsetDateTime.now(),
        lastAccessedById = UUID.randomUUID(),
        lastAccessedAt = OffsetDateTime.now(),
        header = SaleSessionHeader(
            referenceNumber = null, contactId = UUID.randomUUID(), soldById = null, dateSold = null, notes = null
        ),
        saleLines = emptyList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        totals = SaleSessionTotals.ZERO,
    )
}
