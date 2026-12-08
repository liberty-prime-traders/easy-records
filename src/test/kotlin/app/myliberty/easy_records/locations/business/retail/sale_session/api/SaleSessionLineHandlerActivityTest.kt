package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolver
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBarcodeLineFolder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineAdjustmentReconciler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContextBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionLineHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@WithDefaultLocationSession
class SaleSessionLineHandlerActivityTest {

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 7L
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java)
    private val saleSessionValidator = mock(SaleSessionValidator::class.java)
    private val saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java)
    private val productBarcodeDataFetcher = mock(ProductBarcodeDataFetcher::class.java)
    private val saleSessionLineHandler = SaleSessionLineHandler(
        saleSessionStore = saleSessionStore,
        saleSessionBarcodeLineFolder = SaleSessionBarcodeLineFolder(
            ScannedBarcodeResolver(productBarcodeDataFetcher, mock(LocationProductDataFetcher::class.java)),
            mock(ModuleGuard::class.java)
        ),
        saleSessionValidator = saleSessionValidator,
        saleSessionUpdateFinalizer = saleSessionUpdateFinalizer,
        saleSessionStockOverlay = mock(SaleSessionStockOverlay::class.java) { invocation -> invocation.getArgument(0) },
        saleSessionLineChangeApplier = SaleSessionLineChangeApplier(
            saleSessionLineChangeContextBuilder = mock(SaleSessionLineChangeContextBuilder::class.java),
            saleSessionLineAdjustmentReconciler = mock(SaleSessionLineAdjustmentReconciler::class.java),
            stockReserver = mock(StockReserver::class.java),
        ),
        saleSessionLineActivityRecorder = SaleSessionLineActivityRecorder(
            saleActivityRecorder = saleActivityRecorder,
            quantityBreakdownFactory = quantityBreakdownFactory,
        ),
    )

    @Test
    fun `removing a line writes one line-removed row naming its product by its print label`() {
        val line = SaleSessionLine(
            identity = SessionIdentity.mintFreshIdentity(),
            locationProductId = UUID.randomUUID(),
            productLabel = "LPRD1 - Sweeteners - Sugar",
            productPrintLabel = "LPRD1 - Sugar",
            userProvidedQuantity = BigDecimal("2"),
            unitId = UUID.randomUUID(),
            baseUnitId = UUID.randomUUID(),
            storageUnitsPerUserProvidedUnit = 1L,
            lineTotal = BigDecimal("30.00"),
            defaultSalePrice = BigDecimal("15.00"),
        )
        `when`(saleSessionStore.load(sessionId)).thenReturn(
            SaleSessionBuilder(sessionId)
                .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
                .withSaleLines(listOf(line))
                .build()
                .copy(sessionRef = sessionRef)
        )

        saleSessionLineHandler.applyLineChanges(sessionId, SaleSessionLineRequestDto(removals = listOf(line.identity)))

        verify(saleActivityRecorder).recordSucceededAll(
            listOf(
                SucceededSaleActivity(
                    SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet()),
                    SaleActivityAction.LINE_REMOVED,
                    mapOf(SaleActivityDetail.PRODUCT to "LPRD1 - Sugar"),
                )
            )
        )
    }

    private fun emptySession() = SaleSessionBuilder(sessionId)
        .withHeader(SaleSessionHeader(null, UUID.randomUUID(), null, null, null))
        .build()
        .copy(sessionRef = sessionRef)

    @Test
    fun `an addition the session refuses is reported as a line-added failure`() {
        val saleSession = emptySession()
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)
        doThrow(SaleFailure(SaleFailureCode.Session.ACTION_NOT_ALLOWED, "Lines cannot be added."))
            .`when`(saleSessionValidator).guardAllowed(saleSession, SaleSessionAction.ADD_LINE)
        val lineRequestDto = SaleSessionLineRequestDto(
            additions = listOf(
                SaleSessionLineAddDto(UUID.randomUUID(), PositiveUserProvidedQuantity.of(BigDecimal.ONE))
            )
        )

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionLineHandler.applyLineChanges(sessionId, lineRequestDto)
        }

        assertEquals(SaleActivityAction.LINE_ADDED, saleFailure.action)
    }

    @Test
    fun `an update to a line that is not on the session is reported as a line-quantity-changed failure`() {
        `when`(saleSessionStore.load(sessionId)).thenReturn(emptySession())
        val lineRequestDto = SaleSessionLineRequestDto(
            updates = listOf(
                SaleSessionLineUpdateDto(
                    identity = SessionIdentity.mintFreshIdentity(),
                    userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
                    unitId = UUID.randomUUID(),
                )
            )
        )

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionLineHandler.applyLineChanges(sessionId, lineRequestDto)
        }

        assertEquals(SaleFailureCode.Line.UPDATE_NOT_IN_SESSION, saleFailure.code)
        assertEquals(SaleActivityAction.LINE_QUANTITY_CHANGED, saleFailure.action)
    }

    @Test
    fun `a refused scan is logged as a line-added failure and answered beside the session it left unchanged`() {
        val saleSession = emptySession()
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)

        saleSessionLineHandler.applyLineChanges(
            sessionId, SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf("5901234123457"))
        )

        verify(saleActivityRecorder).recordFailed(
            SaleActivityContext(sessionId = sessionId, sessionRef = sessionRef, saleIds = emptySet()),
            SaleActivityAction.LINE_ADDED,
            SaleFailureCode.Line.BARCODE_NOT_REGISTERED,
            NOT_REGISTERED,
        )
        verify(saleSessionUpdateFinalizer).finalizeReportingRefusals(
            saleSession, listOf(RefusedBarcodeDto("5901234123457", NOT_REGISTERED, canRegisterBarcode = false))
        )
    }

    @Test
    fun `a scan batch is remembered on the session it was applied to`() {
        val saleSession = emptySession()
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)
        val scanBatchId = UUID.randomUUID()

        saleSessionLineHandler.applyLineChanges(
            sessionId,
            SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf("5901234123457"), scanBatchId = scanBatchId)
        )

        verify(saleSessionUpdateFinalizer).finalizeReportingRefusals(
            saleSession.copy(lastProcessedScanBatchId = scanBatchId),
            listOf(RefusedBarcodeDto("5901234123457", NOT_REGISTERED, canRegisterBarcode = false))
        )
    }

    @Test
    fun `a replayed scan batch reports its refusals again without logging them twice`() {
        val scanBatchId = UUID.randomUUID()
        val saleSession = emptySession().copy(lastProcessedScanBatchId = scanBatchId)
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)

        saleSessionLineHandler.applyLineChanges(
            sessionId,
            SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf("5901234123457"), scanBatchId = scanBatchId)
        )

        verifyNoInteractions(saleActivityRecorder)
        verify(saleSessionUpdateFinalizer).finalizeReportingRefusals(
            saleSession, listOf(RefusedBarcodeDto("5901234123457", NOT_REGISTERED, canRegisterBarcode = false))
        )
    }

    @Test
    fun `a refused scan in a request that fails is not logged, so a retry of the request logs it once`() {
        val saleSession = emptySession()
        `when`(saleSessionStore.load(sessionId)).thenReturn(saleSession)
        doThrow(SaleFailure(SaleFailureCode.Session.ACTION_NOT_ALLOWED, "Lines cannot be added."))
            .`when`(saleSessionValidator).guardAllowed(saleSession, SaleSessionAction.ADD_LINE)
        val lineRequestDto = SaleSessionLineRequestDto(
            additions = listOf(
                SaleSessionLineAddDto(UUID.randomUUID(), PositiveUserProvidedQuantity.of(BigDecimal.ONE))
            ),
            barcodesToAddOrIncrement = listOf("5901234123457"),
        )

        assertThrows(SaleFailure::class.java) { saleSessionLineHandler.applyLineChanges(sessionId, lineRequestDto) }

        verifyNoInteractions(saleActivityRecorder)
    }

    companion object {
        private const val NOT_REGISTERED = "Barcode 5901234123457 is not registered to any product"
    }
}
