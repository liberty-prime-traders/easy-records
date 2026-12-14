package app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api

import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.SalePaymentIntentEntity
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.SalePaymentIntentRepository
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.DateTimes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class SalePaymentIntentServiceTest {

    private val saleId = UUID.randomUUID()
    private val sessionPaymentKey = UUID.randomUUID()
    private val salePaymentId = UUID.randomUUID()
    private val savedIntents = mutableListOf<SalePaymentIntentEntity>()

    private val salePaymentIntentRepository = mock(SalePaymentIntentRepository::class.java) { invocation ->
        when (invocation.method.name) {
            "saveAndFlush" -> invocation.getArgument<SalePaymentIntentEntity>(0).also { intentBeingSaved ->
                if (intentBeingSaved.id == null) stampAsPersisted(intentBeingSaved)
                savedIntents += intentBeingSaved
            }
            else -> null
        }
    }
    private val salePaymentIntentService = SalePaymentIntentService(salePaymentIntentRepository)

    @Test
    fun `recording the same session payment twice returns the first row and writes no second one`() {
        val existingIntent = intent(SalePaymentIntentStatus.PENDING)
        `when`(salePaymentIntentRepository.findBySessionRefAndSessionPaymentKey(SESSION_REF, sessionPaymentKey))
            .thenReturn(existingIntent)

        val snapshot = salePaymentIntentService.record(newIntent())

        assertEquals(existingIntent.referenceNumber, snapshot.referenceNumber)
        assertTrue(savedIntents.isEmpty())
    }

    @Test
    fun `a new intent is written as pending with the payment's own figures and no resolution`() {
        salePaymentIntentService.record(newIntent())

        val written = savedIntents.single()
        assertEquals(SalePaymentIntentStatus.PENDING, written.status)
        assertEquals(BigDecimal("25.00"), written.amount)
        assertEquals(sessionPaymentKey, written.sessionPaymentKey)
        assertNull(written.salePaymentId)
        assertNull(written.cancelReason)
        assertNull(written.resolvedOn)
        assertNull(written.resolvedById)
    }

    @Test
    fun `cancelling a pending intent records the reason and who resolved it`() {
        val pendingIntent = intent(SalePaymentIntentStatus.PENDING)
        `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey))
            .thenReturn(pendingIntent)

        val wasRecorded = salePaymentIntentService.cancelIfRecorded(
            saleId, sessionPaymentKey, SalePaymentIntentCancelReason.REMOVED_IN_SESSION
        )

        assertTrue(wasRecorded)
        assertEquals(SalePaymentIntentStatus.CANCELLED, pendingIntent.status)
        assertEquals(SalePaymentIntentCancelReason.REMOVED_IN_SESSION, pendingIntent.cancelReason)
        assertNotNull(pendingIntent.resolvedOn)
        assertNotNull(pendingIntent.resolvedById)
    }

    @Test
    fun `cancelling a payment that never had an intent changes nothing and is not an error`() {
        `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey)).thenReturn(null)

        val wasRecorded = salePaymentIntentService.cancelIfRecorded(
            saleId, sessionPaymentKey, SalePaymentIntentCancelReason.REMOVED_IN_SESSION
        )

        assertFalse(wasRecorded)
        assertTrue(savedIntents.isEmpty())
    }

    @Test
    fun `an intent that is already confirmed or cancelled cannot be cancelled`() {
        listOf(SalePaymentIntentStatus.CONFIRMED, SalePaymentIntentStatus.CANCELLED).forEach { resolvedStatus ->
            val resolvedIntent = intent(resolvedStatus)
            `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey))
                .thenReturn(resolvedIntent)

            val saleFailure = assertThrows<SaleFailure> {
                salePaymentIntentService.cancelIfRecorded(
                    saleId, sessionPaymentKey, SalePaymentIntentCancelReason.SALE_VOIDED
                )
            }

            assertEquals(SaleFailureCode.PaymentIntent.INVALID_TRANSITION, saleFailure.code)
            assertEquals(resolvedStatus, resolvedIntent.status)
        }
    }

    @Test
    fun `an intent that is already confirmed or cancelled cannot be confirmed`() {
        listOf(SalePaymentIntentStatus.CONFIRMED, SalePaymentIntentStatus.CANCELLED).forEach { resolvedStatus ->
            val resolvedIntent = intent(resolvedStatus)
            `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey))
                .thenReturn(resolvedIntent)

            val saleFailure = assertThrows<SaleFailure> {
                salePaymentIntentService.confirmPosted(saleId, mapOf(sessionPaymentKey to salePaymentId))
            }

            assertEquals(SaleFailureCode.PaymentIntent.INVALID_TRANSITION, saleFailure.code)
            assertEquals(resolvedStatus, resolvedIntent.status)
        }
    }

    @Test
    fun `confirming posted payments links each intent to the payment it became and skips payments without an intent`() {
        val pendingIntent = intent(SalePaymentIntentStatus.PENDING)
        val keyWithoutIntent = UUID.randomUUID()
        `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, sessionPaymentKey))
            .thenReturn(pendingIntent)
        `when`(salePaymentIntentRepository.findBySaleIdAndSessionPaymentKey(saleId, keyWithoutIntent)).thenReturn(null)

        salePaymentIntentService.confirmPosted(
            saleId, mapOf(sessionPaymentKey to salePaymentId, keyWithoutIntent to UUID.randomUUID())
        )

        assertEquals(SalePaymentIntentStatus.CONFIRMED, pendingIntent.status)
        assertEquals(salePaymentId, pendingIntent.salePaymentId)
        assertNotNull(pendingIntent.resolvedOn)
        assertEquals(1, savedIntents.size)
    }

    @Test
    fun `voiding a sale cancels every pending intent on it`() {
        val firstPendingIntent = intent(SalePaymentIntentStatus.PENDING)
        val secondPendingIntent = intent(SalePaymentIntentStatus.PENDING)
        `when`(salePaymentIntentRepository.findBySaleIdAndStatus(saleId, SalePaymentIntentStatus.PENDING))
            .thenReturn(listOf(firstPendingIntent, secondPendingIntent))

        val cancelledCount = salePaymentIntentService.cancelPendingForSale(
            saleId, SalePaymentIntentCancelReason.SALE_VOIDED
        )

        assertEquals(2, cancelledCount)
        listOf(firstPendingIntent, secondPendingIntent).forEach { cancelledIntent ->
            assertEquals(SalePaymentIntentStatus.CANCELLED, cancelledIntent.status)
            assertEquals(SalePaymentIntentCancelReason.SALE_VOIDED, cancelledIntent.cancelReason)
        }
    }

    private fun newIntent() = NewSalePaymentIntent(
        saleId = saleId,
        sessionRef = SESSION_REF,
        sessionPaymentKey = sessionPaymentKey,
        paymentMethodId = UUID.randomUUID(),
        amount = BigDecimal("25.00"),
        reference = null,
        paymentDate = null,
    )

    private fun intent(status: SalePaymentIntentStatus) = SalePaymentIntentEntity(
        saleId = saleId,
        sessionRef = SESSION_REF,
        sessionPaymentKey = sessionPaymentKey,
        status = status,
        amount = BigDecimal("25.00"),
        paymentMethodId = UUID.randomUUID(),
        reference = null,
        paymentDate = null,
    ).also { stampAsPersisted(it) }

    private fun stampAsPersisted(salePaymentIntentEntity: SalePaymentIntentEntity) {
        salePaymentIntentEntity.id = UUID.randomUUID()
        salePaymentIntentEntity.referenceNumber = "SLPIN000001"
        salePaymentIntentEntity.createdById = UUID.randomUUID()
        salePaymentIntentEntity.createdOn = DateTimes.Offset.Now.organization()
    }

    companion object {
        private const val SESSION_REF = 4L
    }
}
