package app.myliberty.easy_records.locations.business.retail.sale_session.api

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolver
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionBarcodeLineFolder
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineActivityRecorder
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.PriceAdjustmentMethod
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionInMemoryStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineAdjustmentReconciler
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContext
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionLineChangeContextBuilder
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStockOverlay
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentDirection
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.api.AdjustmentReasonService
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.handler.SaleSessionLineHandler
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.PendingConsolidation
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionAdjustment
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity

class SaleSessionLineHandlerRemovalTest {

    private val baseUnitId = UUID.randomUUID()
    private var sessionHandedToFinalizer: SaleSession? = null
    private val stockReserver = mock(StockReserver::class.java)
    private val saleSessionStore = SaleSessionInMemoryStore()
    private val saleSessionLineHandler = SaleSessionLineHandler(
        saleSessionStore = saleSessionStore,
        saleSessionBarcodeLineFolder = SaleSessionBarcodeLineFolder(
            ScannedBarcodeResolver(
                mock(ProductBarcodeDataFetcher::class.java), mock(LocationProductDataFetcher::class.java)
            ),
            mock(ModuleGuard::class.java)
        ),
        saleSessionValidator = SaleSessionValidator(
            mock(AdjustmentReasonService::class.java), mock(LocationProductService::class.java)
        ),
        saleSessionUpdateFinalizer = mock(SaleSessionUpdateFinalizer::class.java) { invocation ->
            sessionHandedToFinalizer = invocation.getArgument(0)
            null
        },
        saleSessionStockOverlay = mock(SaleSessionStockOverlay::class.java) { invocation -> invocation.getArgument(0) },
        saleSessionLineChangeApplier = SaleSessionLineChangeApplier(
            saleSessionLineChangeContextBuilder = mock(SaleSessionLineChangeContextBuilder::class.java) {
                SaleSessionLineChangeContext(
                    locationProductSummariesById = emptyMap(),
                    defaultSalePricesByLocationProductId = emptyMap(),
                    newStorageUnitsPerUserProvidedUnitByLineKey = emptyMap(),
                    storageUnitsPerBaseUnitByBaseUnitId = mapOf(baseUnitId to 1L),
                )
            },
            saleSessionLineAdjustmentReconciler = mock(SaleSessionLineAdjustmentReconciler::class.java) {
                emptyList<SaleSessionAdjustment>()
            },
            stockReserver = stockReserver,
        ),
        saleSessionLineActivityRecorder = SaleSessionLineActivityRecorder(
            saleActivityRecorder = mock(SaleActivityRecorder::class.java),
            quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java),
        ),
    )

    private fun saleLine(identity: SessionIdentity, productLabel: String, quantity: String) = SaleSessionLine(
        identity = identity,
        locationProductId = UUID.randomUUID(),
        productLabel = productLabel,
        productPrintLabel = productLabel,
        userProvidedQuantity = BigDecimal(quantity),
        unitId = baseUnitId,
        baseUnitId = baseUnitId,
        storageUnitsPerUserProvidedUnit = 1L,
        lineTotal = BigDecimal(quantity) * BigDecimal("10.00"),
        defaultSalePrice = BigDecimal("10.00"),
    )

    private val persistedMilkLine = saleLine(SessionIdentity.persisted(UUID.randomUUID()), "Milk", "3")
    private val persistedSugarLine = saleLine(SessionIdentity.persisted(UUID.randomUUID()), "Sugar", "2")
    private val unsavedTeaLine = saleLine(SessionIdentity.mintFreshIdentity(), "Tea", "1")

    private fun savedSession(vararg saleLines: SaleSessionLine): SaleSession = SaleSession(
        sessionId = UUID.randomUUID(),
        locationId = UUID.randomUUID(),
        saleId = UUID.randomUUID(),
        saleVersion = 1L,
        productsVersion = 4L,
        productsReservedAtVersion = 4L,
        originalStatus = SaleStatus.DRAFT,
        createdById = UUID.randomUUID(),
        createdAt = OffsetDateTime.now(),
        lastUpdatedAt = OffsetDateTime.now(),
        lastAccessedById = UUID.randomUUID(),
        lastAccessedAt = OffsetDateTime.now(),
        header = SaleSessionHeader(
            referenceNumber = null, contactId = UUID.randomUUID(), soldById = null, dateSold = null, notes = null
        ),
        saleLines = saleLines.toList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        totals = SaleSessionTotals.ZERO,
    ).also(saleSessionStore::save)

    @Test
    fun `a removal drops the line, releases its stock hold and counts as a product change`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine)

        saleSessionLineHandler.applyLineChanges(
            session.sessionId, SaleSessionLineRequestDto(removals = listOf(persistedMilkLine.identity))
        )

        assertEquals(listOf(persistedSugarLine), sessionHandedToFinalizer!!.saleLines)
        assertEquals(session.productsVersion + 1, sessionHandedToFinalizer!!.productsVersion)
        verify(stockReserver).clearBySaleLineIds(listOf(persistedMilkLine.identity.id!!))
    }

    @Test
    fun `a line edit sent with a removal is kept on the lines that stay`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine)
        val sugarUpdate = SaleSessionLineUpdateDto(
            identity = persistedSugarLine.identity,
            userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal("5")),
            unitId = baseUnitId,
        )

        saleSessionLineHandler.applyLineChanges(
            session.sessionId,
            SaleSessionLineRequestDto(updates = listOf(sugarUpdate), removals = listOf(persistedMilkLine.identity)),
        )

        val keptLine = sessionHandedToFinalizer!!.saleLines.single()
        assertEquals(persistedSugarLine.identity, keptLine.identity)
        assertEquals(0, BigDecimal("5").compareTo(keptLine.userProvidedQuantity))
        assertEquals(0, BigDecimal("50.00").compareTo(keptLine.lineTotal))
    }

    @Test
    fun `an edit to a line that the same request removes is not applied, only the removal is`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine)
        val milkUpdate = SaleSessionLineUpdateDto(
            identity = persistedMilkLine.identity,
            userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal("5")),
            unitId = baseUnitId,
        )

        saleSessionLineHandler.applyLineChanges(
            session.sessionId,
            SaleSessionLineRequestDto(updates = listOf(milkUpdate), removals = listOf(persistedMilkLine.identity)),
        )

        assertEquals(listOf(persistedSugarLine), sessionHandedToFinalizer!!.saleLines)
        verify(stockReserver).clearBySaleLineIds(listOf(persistedMilkLine.identity.id!!))
    }

    @Test
    fun `an edit to a pending consolidation line that the same request removes is kept unedited in the removed lines`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine)
        saleSessionStore.save(
            session.copy(
                saleId = null,
                saleVersion = null,
                kind = SaleSessionKind.PENDING_CONSOLIDATION,
                pendingConsolidation = PendingConsolidation(emptyList(), mapOf(persistedMilkLine.lineKey to "S1")),
            )
        )
        val milkUpdate = SaleSessionLineUpdateDto(
            identity = persistedMilkLine.identity,
            userProvidedQuantity = PositiveUserProvidedQuantity.of(BigDecimal("5")),
            unitId = baseUnitId,
        )

        saleSessionLineHandler.applyLineChanges(
            session.sessionId,
            SaleSessionLineRequestDto(updates = listOf(milkUpdate), removals = listOf(persistedMilkLine.identity)),
        )

        assertEquals(persistedMilkLine, sessionHandedToFinalizer!!.pendingConsolidation!!.removedSaleLines.single().saleLine)
    }

    @Test
    fun `several removals in one request drop every line and release only the saved ones`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine, unsavedTeaLine)

        saleSessionLineHandler.applyLineChanges(
            session.sessionId,
            SaleSessionLineRequestDto(
                removals = listOf(persistedMilkLine.identity, unsavedTeaLine.identity, persistedMilkLine.identity)
            ),
        )

        assertEquals(listOf(persistedSugarLine), sessionHandedToFinalizer!!.saleLines)
        verify(stockReserver).clearBySaleLineIds(listOf(persistedMilkLine.identity.id!!))
    }

    @Test
    fun `removing a line that was never saved needs no stock release`() {
        val session = savedSession(persistedMilkLine, unsavedTeaLine)

        saleSessionLineHandler.applyLineChanges(
            session.sessionId, SaleSessionLineRequestDto(removals = listOf(unsavedTeaLine.identity))
        )

        assertEquals(listOf(persistedMilkLine), sessionHandedToFinalizer!!.saleLines)
        verifyNoInteractions(stockReserver)
    }

    @Test
    fun `removing a line that is not on the session is refused before the session is finalized`() {
        val session = savedSession(persistedMilkLine)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            saleSessionLineHandler.applyLineChanges(
                session.sessionId, SaleSessionLineRequestDto(removals = listOf(SessionIdentity.persisted(UUID.randomUUID())))
            )
        }

        assertEquals("Line not found on session", refusal.message)
        assertNull(sessionHandedToFinalizer)
    }

    @Test
    fun `an adjustment tied to a removed line goes with it`() {
        val session = savedSession(persistedMilkLine, persistedSugarLine)
        val milkDiscount = SaleSessionAdjustment(
            identity = SessionIdentity.mintFreshIdentity(),
            relatedSaleLineIdentity = persistedMilkLine.identity,
            adjustmentReasonId = UUID.randomUUID(),
            direction = AdjustmentDirection.DISCOUNT,
            calculationMethod = PriceAdjustmentMethod.PERCENTAGE,
            value = BigDecimal("10.00"),
            note = null,
            approvedById = null,
        )
        saleSessionStore.save(session.copy(saleAdjustments = listOf(milkDiscount)))

        saleSessionLineHandler.applyLineChanges(
            session.sessionId, SaleSessionLineRequestDto(removals = listOf(persistedMilkLine.identity))
        )

        assertEquals(emptyList<SaleSessionAdjustment>(), sessionHandedToFinalizer!!.saleAdjustments)
    }
}
