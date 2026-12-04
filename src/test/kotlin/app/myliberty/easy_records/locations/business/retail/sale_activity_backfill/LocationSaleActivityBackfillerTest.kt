package app.myliberty.easy_records.locations.business.retail.sale_activity_backfill

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillEvent
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillInsert
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityBackfillStore
import app.myliberty.easy_records.organizations.business.core.payment_method.api.PaymentMethodDataFetcher
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.business.reference_number.ReferenceNumberGenerator
import app.myliberty.easy_records.util.model.TableName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

class LocationSaleActivityBackfillerTest {

    private val saleActivityBackfillStore = mock(SaleActivityBackfillStore::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val paymentMethodDataFetcher = mock(PaymentMethodDataFetcher::class.java)
    private val quantityBreakdownFactory = mock(QuantityBreakdownFactory::class.java)
    private val referenceNumberGenerator = mock(ReferenceNumberGenerator::class.java)
    private val locationSaleActivityBackfiller = LocationSaleActivityBackfiller(
        saleActivityBackfillStore,
        locationProductDataFetcher,
        paymentMethodDataFetcher,
        quantityBreakdownFactory,
        referenceNumberGenerator
    )

    private val afterSaleId = UUID(0L, 0L)
    private val firstSaleId = UUID.randomUUID()
    private val secondSaleId = UUID.randomUUID()
    private val saleWithoutHistoryId = UUID.randomUUID()
    private val saleIds = listOf(firstSaleId, secondSaleId, saleWithoutHistoryId)

    @Test
    fun `no sales left without activity ends the run`() {
        `when`(saleActivityBackfillStore.findSaleIdsWithoutActivityAfter(afterSaleId, 200)).thenReturn(emptyList())

        assertNull(locationSaleActivityBackfiller.backfillNextBatch(afterSaleId, dryRun = false))
    }

    @Test
    fun `a sale keeps one session for its whole history and references follow the event order`() {
        val events = listOf(
            event(firstSaleId, SaleActivityAction.DRAFT_SAVED),
            event(secondSaleId, SaleActivityAction.SALE_CONFIRMED),
            event(firstSaleId, SaleActivityAction.SALE_CONFIRMED),
        )
        stubBatch(events)
        val capturedInserts = captureInserts()

        val batch = locationSaleActivityBackfiller.backfillNextBatch(afterSaleId, dryRun = false)!!

        val inserts = capturedInserts.single()
        assertEquals(listOf("SLACT000001", "SLACT000002", "SLACT000003"), inserts.map { it.referenceNumber })
        val firstSaleInserts = inserts.filter { it.saleId == firstSaleId }
        assertEquals(1, firstSaleInserts.map { it.sessionId }.distinct().size)
        assertEquals(1, firstSaleInserts.map { it.sessionRef }.distinct().size)
        assertEquals(2, inserts.map { it.sessionId }.distinct().size)
        assertEquals(3, batch.activityRowCount)
        assertEquals(1, batch.salesWithoutAuditHistoryCount)
        assertEquals(saleWithoutHistoryId, batch.lastSaleId)
    }

    @Test
    fun `a dry run counts what it would write and writes nothing`() {
        stubBatch(listOf(event(firstSaleId, SaleActivityAction.DRAFT_SAVED)))

        val batch = locationSaleActivityBackfiller.backfillNextBatch(afterSaleId, dryRun = true)!!

        assertEquals(1, batch.activityRowCount)
        assertEquals(2, batch.salesWithoutAuditHistoryCount)
        verify(saleActivityBackfillStore, never()).allocateSessionRef()
        verify(referenceNumberGenerator, never()).generateBulk(TableName.SALE_ACTIVITY, 1)
    }

    private fun stubBatch(events: List<SaleActivityBackfillEvent>) {
        `when`(saleActivityBackfillStore.findSaleIdsWithoutActivityAfter(afterSaleId, 200)).thenReturn(saleIds)
        `when`(saleActivityBackfillStore.findAuditedEvents(saleIds)).thenReturn(events)
        `when`(locationProductDataFetcher.findSummaryByIds(emptyList())).thenReturn(emptyMap())
        `when`(quantityBreakdownFactory.forBaseUnits(emptyList())).thenReturn(emptyMap())
        `when`(paymentMethodDataFetcher.getNamesById()).thenReturn(emptyMap())
        `when`(referenceNumberGenerator.generateBulk(TableName.SALE_ACTIVITY, events.size))
            .thenReturn(events.indices.map { "SLACT%06d".format(it + 1) })
        var nextSessionRef = 0L
        `when`(saleActivityBackfillStore.allocateSessionRef()).thenAnswer { ++nextSessionRef }
    }

    private fun captureInserts(): MutableList<List<SaleActivityBackfillInsert>> {
        val capturedInserts = mutableListOf<List<SaleActivityBackfillInsert>>()
        doAnswer { invocation ->
            capturedInserts.add(invocation.getArgument<List<SaleActivityBackfillInsert>>(0))
            null
        }.`when`(saleActivityBackfillStore).insertAll(anyList())
        return capturedInserts
    }

    private fun event(saleId: UUID, action: SaleActivityAction) = SaleActivityBackfillEvent(
        saleId = saleId,
        occurredOnEpochMillis = 1_700_000_000_000L,
        createdById = UUID.randomUUID(),
        action = action,
        beforeValue = null,
        afterValue = null,
        locationProductId = null,
        paymentMethodId = null,
        amount = null,
        reason = null,
        adjustmentReasonId = null,
        lineScoped = null,
        unitId = null,
        previousUnitId = null,
    )
}
