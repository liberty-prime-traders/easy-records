package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityContext
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineAdjustmentReconciler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContextBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.support.WithDefaultLocationSession
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class SaleSessionLineHandlerActivityTest {

    private val sessionId = UUID.randomUUID()
    private val sessionRef = 7L
    private val saleSessionStore = mock(SaleSessionStore::class.java)
    private val saleActivityRecorder = mock(SaleActivityRecorder::class.java)
    private val quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java)
    private val saleSessionLineHandler = SaleSessionLineHandler(
        saleSessionStore = saleSessionStore,
        saleSessionValidator = mock(SaleSessionValidator::class.java),
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java),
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
}
