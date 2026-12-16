package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolver
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_payment.api.SalePaymentService
import app.myliberty.easy_records.locations.business.retail.sale_payment_intent.api.SalePaymentIntentService
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBarcodeLineFolder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionDraftRecovery
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionPaymentRemoveDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionLineHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionPaymentHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentAdder
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.SessionPaymentRemover
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionHandlerRefusalTest {

    private val sessionId = UUID.randomUUID()
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val salePaymentService = mock(SalePaymentService::class.java)
    private val saleSessionLineChangeApplier = mock(SaleSessionLineChangeApplier::class.java)
    private val saleSessionValidator = SaleSessionValidator(
        mock(AdjustmentReasonService::class.java), mock(LocationProductService::class.java)
    )

    private val saleSessionLineHandler = SaleSessionLineHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = saleSessionValidator,
        saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
        saleSessionStockOverlay = mock(SaleSessionStockOverlay::class.java),
        saleSessionLineChangeApplier = saleSessionLineChangeApplier,
        saleSessionLineActivityRecorder = mock(SaleSessionLineActivityRecorder::class.java),
        saleSessionBarcodeLineFolder = SaleSessionBarcodeLineFolder(
            ScannedBarcodeResolver(
                mock(ProductBarcodeDataFetcher::class.java), mock(LocationProductDataFetcher::class.java)
            ),
            mock(ModuleGuard::class.java)
        ),
    )

    private val salePaymentIntentService = mock(SalePaymentIntentService::class.java)
    private val stagedPaymentPoster = mock(StagedPaymentPoster::class.java)
    private val sessionPaymentActivityRecorder = SessionPaymentActivityRecorder(
        saleActivityRecorder,
        mock(PaymentMethodDataFetcher::class.java),
    )
    private val saleSessionPaymentHandler = SaleSessionPaymentHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = saleSessionValidator,
        saleSessionDraftRecovery = mock(SaleSessionDraftRecovery::class.java) { it.getArgument<SaleSession>(0) },
        sessionPaymentAdder = SessionPaymentAdder(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            saleActivityRecorder = saleActivityRecorder,
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            stagedPaymentPoster = stagedPaymentPoster,
            saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
            paymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java).also {
                `when`(it.isAcceptedAtPointOfSale(anyNonNull(UUID::class.java))).thenReturn(true)
            },
        ),
        sessionPaymentRemover = SessionPaymentRemover(
            salePaymentService = salePaymentService,
            salePaymentIntentService = salePaymentIntentService,
            sessionPaymentActivityRecorder = sessionPaymentActivityRecorder,
            saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
        ),
    )

    @Test
    fun `an update to a line that is not in the session is refused before any change is applied`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(emptySession())
        val updateToMissingLine = SaleSessionLineUpdateDto(
            identity = SessionIdentity.mintFreshIdentity(),
            userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
            unitId = UUID.randomUUID(),
        )

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionLineHandler.applyLineChanges(
                sessionId, SaleSessionLineRequestDto(updates = listOf(updateToMissingLine))
            )
        }

        assertEquals("Attempted to update a line that is not in the session", refusal.message)
        verifyNoInteractions(saleSessionLineChangeApplier, saleSessionUpdateFinalizer)
    }

    @Test
    fun `removing a payment that is not on the session is refused and nothing is voided`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(emptySession())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionPaymentHandler.remove(
                sessionId, SaleSessionPaymentRemoveDto(identity = SessionIdentity.mintFreshIdentity())
            )
        }

        assertEquals("Payment not found on session", refusal.message)
        verifyNoInteractions(salePaymentService, saleSessionUpdateFinalizer)
    }

    @Test
    fun `a payment on a confirmed session that has lost its sale id is refused and nothing is persisted`() {
        val owingTotals = SaleSessionTotals.ZERO.copy(receivableTotal = BigDecimal("30.00"))
        val confirmedSessionWithoutSaleId = emptySession().copy(
            originalStatus = SaleStatus.CONFIRMED,
            saleId = null,
            saleVersion = null,
            totals = owingTotals,
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(confirmedSessionWithoutSaleId)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionPaymentHandler.add(
                sessionId,
                SaleSessionPaymentAddDto(
                    paymentMethodId = UUID.randomUUID(),
                    amount = PositiveMoney.of(BigDecimal("10.00")),
                ),
            )
        }

        assertEquals("CONFIRMED session is missing a saleId", refusal.message)
        verifyNoInteractions(salePaymentService, saleSessionUpdateFinalizer)
    }

    private fun emptySession(): SaleSession =
        SaleSessionBuilder(sessionId)
            .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
            .build()
}
