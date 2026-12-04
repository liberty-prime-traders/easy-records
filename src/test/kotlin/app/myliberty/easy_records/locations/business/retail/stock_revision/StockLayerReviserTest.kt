package app.myliberty.easy_records.locations.business.retail.stock_revision

import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.ConsumerReplayPlan
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockEntryResetPlan
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRecorder
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockReplacementLayerRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.revision.StockRevisionCommitter
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.business.reference_number.ReferenceNumberGenerator
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockLayerReviserTest {

    private val stockRevisionCommitter = mock(StockRevisionCommitter::class.java)
    private val stockReplacementLayerRecorder = mock(StockReplacementLayerRecorder::class.java)
    private val netConsumptionCalculator = mock(NetConsumptionCalculator::class.java)
    private val resetPlanner = mock(ResetPlanner::class.java)
    private val replayPlanner = mock(ReplayPlanner::class.java)
    private val referenceNumberGenerator = mock(ReferenceNumberGenerator::class.java)
    private val stockRevisionRepository = mock(StockRevisionRepository::class.java)
    private val productStockBreakdownProvider = mock(ProductStockBreakdownProvider::class.java)
    private val stockLayerReviser = StockLayerReviser(
        stockRevisionCommitter,
        stockReplacementLayerRecorder,
        netConsumptionCalculator,
        resetPlanner,
        replayPlanner,
        referenceNumberGenerator,
        stockRevisionRepository,
        productStockBreakdownProvider,
    )

    private val locationProductId = UUID.randomUUID()
    private val stockEntryBeingRevisedId = UUID.randomUUID()
    private val replacementStockEntryId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val quantityBreakdown = QuantityBreakdown.forBaseUnit(
        listOf(BreakdownUnit(unitId, "pcs", 1L, unitId, OffsetDateTime.parse("2026-11-01T10:00:00Z"))), unitId
    )
    private val stockRevisionReferenceNumber = "STRV000001"
    private val stockEntryResetPlan = StockEntryResetPlan(stockEntryBeingRevisedId, locationProductId, emptyList())
    private val consumerReplayPlans = emptyList<ConsumerReplayPlan>()
    private val replacementLayerRequest = StockReplacementLayerRequest(
        locationProductId,
        StockItemSource.PURCHASE,
        MovementType.PURCHASE_RECEIVED,
        "DOC1",
        "DOCL2",
        stockRevisionReferenceNumber,
        BigDecimal.ONE,
        unitId,
        1L,
        BigDecimal("5.00"),
        stockEntryBeingRevisedId
    )
    private val referencesHandedToFactory = mutableListOf<String>()
    private val stockLayerRevisionRequest = StockLayerRevisionRequest(
        sourceType = StockRevisionSourceType.DELIVERY_LINE,
        sourceReferenceNumber = "DOCL2",
        locationProductId = locationProductId,
        stockEntryBeingRevisedId = stockEntryBeingRevisedId,
        reason = "Miscounted",
        stockReplacementLayerRequestFactory = { drawnReferenceNumber ->
            referencesHandedToFactory.add(drawnReferenceNumber)
            replacementLayerRequest
        },
    )

    private fun unusedRevisionEntity() = StockRevisionEntity(
        sourceType = StockRevisionSourceType.DELIVERY_LINE,
        sourceReferenceNumber = "",
        revisedStockEntryId = stockEntryBeingRevisedId,
        replacementStockEntryId = replacementStockEntryId,
        reason = "",
    )

    private fun consumption(movementType: MovementType) = StockEntryConsumptionTestData.consumption(
        movementType,
        stockEntryId = stockEntryBeingRevisedId,
        locationProductId = locationProductId,
        unitId = unitId,
        documentReference = "DOC9",
        detailReference = "DOCL9",
    )

    private fun stubCollaborators(consumptions: List<StockEntryConsumption>) {
        `when`(productStockBreakdownProvider.forLocationProduct(locationProductId)).thenReturn(quantityBreakdown)
        `when`(referenceNumberGenerator.generateSingle(TableName.STOCK_REVISION))
            .thenReturn(stockRevisionReferenceNumber)
        `when`(netConsumptionCalculator.calculateNetConsumptions(stockEntryBeingRevisedId)).thenReturn(consumptions)
        `when`(
            resetPlanner.plan(stockEntryBeingRevisedId, consumptions, stockRevisionReferenceNumber, quantityBreakdown)
        ).thenReturn(stockEntryResetPlan)
        `when`(stockReplacementLayerRecorder.record(replacementLayerRequest)).thenReturn(replacementStockEntryId)
        `when`(replayPlanner.planReplayForExecution(consumptions, stockRevisionReferenceNumber, quantityBreakdown))
            .thenReturn(consumerReplayPlans)
        `when`(stockRevisionRepository.save(any(StockRevisionEntity::class.java) ?: unusedRevisionEntity()))
            .thenAnswer { it.arguments[0] }
    }

    @Test
    fun `the layer is drained, the replacement recorded before the replay, and the revision row saved last`() {
        stubCollaborators(emptyList())

        stockLayerReviser.revise(stockLayerRevisionRequest)

        val ordered = inOrder(stockRevisionCommitter, stockReplacementLayerRecorder, stockRevisionRepository)
        ordered.verify(stockRevisionCommitter).commitReset(stockEntryResetPlan, quantityBreakdown)
        ordered.verify(stockReplacementLayerRecorder).record(replacementLayerRequest)
        ordered.verify(stockRevisionCommitter).commitReplay(
            consumerReplayPlans, replacementStockEntryId, quantityBreakdown
        )
        ordered.verify(stockRevisionRepository).save(any(StockRevisionEntity::class.java) ?: unusedRevisionEntity())
    }

    @Test
    fun `the factory receives the reference drawn once and the same reference is on the saved revision`() {
        stubCollaborators(emptyList())

        val stockRevisionOutcome = stockLayerReviser.revise(stockLayerRevisionRequest)

        assertEquals(listOf(stockRevisionReferenceNumber), referencesHandedToFactory)
        verify(referenceNumberGenerator).generateSingle(TableName.STOCK_REVISION)
        val stockRevision = stockRevisionOutcome.stockRevision
        assertEquals(stockRevisionReferenceNumber, stockRevision.referenceNumber)
        assertEquals(StockRevisionSourceType.DELIVERY_LINE, stockRevision.sourceType)
        assertEquals("DOCL2", stockRevision.sourceReferenceNumber)
        assertEquals(stockEntryBeingRevisedId, stockRevision.revisedStockEntryId)
        assertEquals(replacementStockEntryId, stockRevision.replacementStockEntryId)
        assertEquals("Miscounted", stockRevision.reason)
    }

    @Test
    fun `a consumer that cannot be restated stops the revision before anything is written`() {
        stubCollaborators(listOf(consumption(MovementType.TRANSFER_OUT)))

        assertThrows(LibertyGenericException::class.java) { stockLayerReviser.revise(stockLayerRevisionRequest) }

        verifyNoInteractions(stockRevisionCommitter, stockReplacementLayerRecorder, stockRevisionRepository)
        assertEquals(emptyList<String>(), referencesHandedToFactory)
    }
}
