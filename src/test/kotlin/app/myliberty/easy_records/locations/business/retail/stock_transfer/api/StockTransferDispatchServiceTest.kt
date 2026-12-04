package app.myliberty.easy_records.locations.business.retail.stock_transfer.api

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.ProductStockBreakdownProvider
import app.myliberty.easy_records.locations.business.core.lock.api.EntityAdvisoryLock
import app.myliberty.easy_records.locations.business.retail.stock.api.availability.StockAvailabilityValidator
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoLayer
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.StockEntryFifoDto
import app.myliberty.easy_records.locations.business.retail.stock.api.read.StockBalanceFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferDispatchLineStockRequest
import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferStockUpdater
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDispatchedHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftDispatchFetcher
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferDraftLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferOrderLocker
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferResponseAssembler
import app.myliberty.easy_records.locations.business.retail.stock_transfer.StockTransferSchemaGateway
import app.myliberty.easy_records.organizations.business.core.location.api.LocationService
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDataFetcher
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderDomainDto
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferOrderService
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraph
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.business.lock.LockNamespaces
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import app.myliberty.easy_records.util.quantity.QuantityBreakdown
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyCollection
import org.mockito.ArgumentMatchers.anyIterable
import org.mockito.Mockito.`when`
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doThrow
import app.myliberty.easy_records.locations.business.retail.stock_transfer.ReconciledTransferLine
import app.myliberty.easy_records.support.anyNonNull
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.invocation.Invocation
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferDispatchServiceTest {

    private val orderId = UUID.randomUUID()
    private val destinationLocationId = UUID.randomUUID()
    private val userId = UUID.randomUUID()
    private val orderReferenceNumber = "ORD-1"

    private val stockTransferOrderService = mock(StockTransferOrderService::class.java)
    private val stockTransferDispatchRepository = mock(StockTransferDispatchRepository::class.java)
    private val stockTransferDraftLineRepository = mock(StockTransferDraftLineRepository::class.java)
    private val stockTransferDispatchLineRepository = mock(StockTransferDispatchLineRepository::class.java)
    private val stockBalanceFetcher = mock(StockBalanceFetcher::class.java)
    private val stockTransferDispatchedHandlerForKafka = mock(StockTransferDispatchedHandlerForKafka::class.java)
    private val stockTransferStockUpdater = mock(StockTransferStockUpdater::class.java)
    private val stockTransferResponseAssembler = mock(StockTransferResponseAssembler::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val locationService = mock(LocationService::class.java)
    private val userQualifier = mock(UserQualifier::class.java)
    private val stockTransferDraftDispatchFetcher = mock(StockTransferDraftDispatchFetcher::class.java)
    private val entityAdvisoryLock = mock(EntityAdvisoryLock::class.java)
    private val stockAvailabilityValidator = mock(StockAvailabilityValidator::class.java)
    private val productStockBreakdownProvider = mock(ProductStockBreakdownProvider::class.java)
    private val stockTransferOrderDataFetcher = mock(StockTransferOrderDataFetcher::class.java)
    private val stockTransferOrderLocker = StockTransferOrderLocker(stockTransferOrderDataFetcher, entityAdvisoryLock)
    private val stockTransferSchemaGateway = mock(StockTransferSchemaGateway::class.java)
    private val unitConversionGraphFacade = mock(UnitConversionGraphFacade::class.java)
    private val stockTransferDispatchService = StockTransferDispatchService(
        stockTransferOrderService = stockTransferOrderService,
        stockTransferDispatchRepository = stockTransferDispatchRepository,
        stockTransferDraftLineRepository = stockTransferDraftLineRepository,
        stockTransferDispatchLineRepository = stockTransferDispatchLineRepository,
        stockBalanceFetcher = stockBalanceFetcher,
        stockTransferDispatchedHandlerForKafka = stockTransferDispatchedHandlerForKafka,
        stockTransferStockUpdater = stockTransferStockUpdater,
        stockTransferResponseAssembler = stockTransferResponseAssembler,
        locationProductDataFetcher = locationProductDataFetcher,
        locationService = locationService,
        userQualifier = userQualifier,
        stockTransferDraftDispatchFetcher = stockTransferDraftDispatchFetcher,
        entityAdvisoryLock = entityAdvisoryLock,
        stockAvailabilityValidator = stockAvailabilityValidator,
        productStockBreakdownProvider = productStockBreakdownProvider,
        stockTransferOrderLocker = stockTransferOrderLocker,
        stockTransferSchemaGateway = stockTransferSchemaGateway,
        unitConversionGraphFacade = unitConversionGraphFacade
    )

    private fun order(status: StockTransferStatus) = StockTransferOrderDomainDto(
        id = orderId,
        referenceNumber = orderReferenceNumber,
        sourceLocationId = UUID.randomUUID(),
        destinationLocationId = destinationLocationId,
        status = status,
        notes = null,
        lineCount = null,
        totalDispatchedCost = BigDecimal.ZERO,
        dispatchedAt = null,
        dispatchedByName = null,
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now()
    )

    @BeforeEach
    fun setUpSourceSession() {
        SessionContextProvider.setSession(
            SessionContext(
                systemUserId = userId,
                organization = OrgSession(UUID.randomUUID(), "org-a", "UTC"),
                location = LocationSession(UUID.randomUUID(), "loc-source", "UTC")
            )
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    private fun givenSingleLineDraft(dispatchId: UUID, locationProductId: UUID, orgProductId: UUID, baseUnitId: UUID) {
        val dispatchEntity = StockTransferDispatchEntity(orderReferenceNumber)
            .also { it.id = dispatchId; it.referenceNumber = "DISPATCH-1" }
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DRAFT))
        `when`(stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber)).thenReturn(dispatchEntity)
        `when`(stockTransferDraftLineRepository.findByStockTransferDispatchId(dispatchId)).thenReturn(
            listOf(
                StockTransferDraftLineEntity(
                    stockTransferDispatchId = dispatchId,
                    locationProductId = locationProductId,
                    userProvidedQuantity = BigDecimal("30.0000"),
                    unitId = baseUnitId,
                    storageUnitsPerUserProvidedUnit = 1L
                )
            )
        )
        `when`(locationProductDataFetcher.getOrgProductIds(listOf(locationProductId)))
            .thenReturn(mapOf(locationProductId to orgProductId))
        `when`(locationProductDataFetcher.findSummaryByIds(listOf(locationProductId))).thenReturn(
            mapOf(
                locationProductId to LocationProductSummaryDto(
                    locationProductId, "P-1", orgProductId, "Rice", "Grain", baseUnitId
                )
            )
        )
        `when`(locationService.getSchemaByLocationId(destinationLocationId)).thenReturn("loc-destination")
    }

    @Test
    fun `dispatch is refused when the destination does not stock the product, and nothing is consumed`() {
        val dispatchId = UUID.randomUUID()
        val locationProductId = UUID.randomUUID()
        val orgProductId = UUID.randomUUID()
        val pieceId = UUID.randomUUID()
        givenSingleLineDraft(dispatchId, locationProductId, orgProductId, pieceId)
        `when`(stockTransferSchemaGateway.readBaseUnitIdsByOrgProductId(anyCollection())).thenReturn(emptyMap())
        val unitConversionGraph = mock(UnitConversionGraph::class.java)
        `when`(unitConversionGraphFacade.getOrLoad()).thenReturn(unitConversionGraph)
        `when`(unitConversionGraph.getStorageUnitId(pieceId)).thenReturn(UUID.randomUUID())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDispatchService.dispatch(orderReferenceNumber)
        }

        assertEquals("The destination location does not stock product $orgProductId", refusal.message)
        verifyNoInteractions(stockTransferStockUpdater, stockTransferDispatchedHandlerForKafka)
    }

    @Test
    fun `dispatch is refused when the destination counts the product in another storage unit, and nothing is consumed`() {
        val dispatchId = UUID.randomUUID()
        val locationProductId = UUID.randomUUID()
        val orgProductId = UUID.randomUUID()
        val sourceBaseUnitId = UUID.randomUUID()
        val destinationBaseUnitId = UUID.randomUUID()
        givenSingleLineDraft(dispatchId, locationProductId, orgProductId, sourceBaseUnitId)
        `when`(stockTransferSchemaGateway.readBaseUnitIdsByOrgProductId(anyCollection()))
            .thenReturn(mapOf(orgProductId to destinationBaseUnitId))
        val unitConversionGraph = mock(UnitConversionGraph::class.java)
        `when`(unitConversionGraphFacade.getOrLoad()).thenReturn(unitConversionGraph)
        `when`(unitConversionGraph.getStorageUnitId(sourceBaseUnitId)).thenReturn(UUID.randomUUID())
        `when`(unitConversionGraph.getStorageUnitId(destinationBaseUnitId)).thenReturn(UUID.randomUUID())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDispatchService.dispatch(orderReferenceNumber)
        }

        assertEquals(StockTransferDispatchService.SOURCE_AND_DESTINATION_STORAGE_UNITS_DIFFER, refusal.message)
        verifyNoInteractions(stockTransferStockUpdater, stockTransferDispatchedHandlerForKafka)
        verifyNoInteractions(stockTransferDispatchRepository)
    }

    @Test
    fun `dispatch is refused for a transfer with no lines before any lock or stock event`() {
        val dispatchId = UUID.randomUUID()
        givenSingleLineDraft(dispatchId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        `when`(stockTransferDraftLineRepository.findByStockTransferDispatchId(dispatchId)).thenReturn(emptyList())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDispatchService.dispatch(orderReferenceNumber)
        }

        assertEquals("Cannot dispatch a transfer with no lines", refusal.message)
        verifyNoInteractions(stockTransferStockUpdater, stockTransferDispatchedHandlerForKafka)
    }

    @Test
    fun `dispatch checks the stock on hand before any stock is consumed`() {
        val dispatchId = UUID.randomUUID()
        givenSingleLineDraft(dispatchId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        doThrow(LibertyGenericException("Not enough stock")).`when`(stockAvailabilityValidator)
            .guardSufficientStock(anyNonNull(), anyNonNull())

        val refusal = assertThrows(LibertyGenericException::class.java) {
            stockTransferDispatchService.dispatch(orderReferenceNumber)
        }

        assertEquals("Not enough stock", refusal.message)
        verifyNoInteractions(stockTransferStockUpdater, stockTransferDispatchLineRepository)
    }

    private fun calls(vararg collaborators: Any, named: Set<String>): List<Invocation> =
        collaborators.flatMap { mockingDetails(it).invocations }
            .filter { it.method.name in named }
            .sortedBy { it.sequenceNumber }

    @Test
    fun `dispatching a draft transfer allocates FIFO lines, drains the source and publishes the event`() {
        val dispatchId = UUID.randomUUID()
        val locationProductId = UUID.randomUUID()
        val orgProductId = UUID.randomUUID()
        val pieceId = UUID.randomUUID()
        val storageRootId = UUID.randomUUID()
        val stockEntryId = UUID.randomUUID()
        val dispatchEntity = StockTransferDispatchEntity(orderReferenceNumber)
            .also { it.id = dispatchId; it.referenceNumber = "DISPATCH-1" }
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DRAFT))
        `when`(stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber)).thenReturn(dispatchEntity)
        `when`(stockTransferDraftLineRepository.findByStockTransferDispatchId(dispatchId)).thenReturn(
            listOf(
                StockTransferDraftLineEntity(
                    stockTransferDispatchId = dispatchId,
                    locationProductId = locationProductId,
                    userProvidedQuantity = BigDecimal("30.0000"),
                    unitId = pieceId,
                    storageUnitsPerUserProvidedUnit = 1L
                )
            )
        )
        `when`(stockBalanceFetcher.getFifoEntriesByProduct(listOf(locationProductId))).thenReturn(
            mapOf(
                locationProductId to listOf(
                    StockEntryFifoDto(
                        "SE-1", locationProductId, BigDecimal("5.0000"),
                        FifoLayer(
                            stockEntryId, BigDecimal("100.0000"), BigDecimal("500.0000"),
                            BigDecimal("100.0000"), BigDecimal("500.0000")
                        )
                    )
                )
            )
        )
        `when`(locationProductDataFetcher.getOrgProductIds(listOf(locationProductId)))
            .thenReturn(mapOf(locationProductId to orgProductId))
        `when`(locationProductDataFetcher.findSummaryByIds(listOf(locationProductId))).thenReturn(
            mapOf(
                locationProductId to LocationProductSummaryDto(
                    locationProductId, "P-1", orgProductId, "Rice", "Grain", pieceId
                )
            )
        )
        `when`(productStockBreakdownProvider.forLocationProducts(anyCollection())).thenReturn(
            mapOf(
                locationProductId to QuantityBreakdown.forBaseUnit(
                    listOf(BreakdownUnit(pieceId, "Piece", 1L, pieceId, OffsetDateTime.now())), pieceId
                )
            )
        )
        `when`(locationService.getSchemaByLocationId(destinationLocationId)).thenReturn("loc-destination")
        `when`(stockTransferSchemaGateway.readBaseUnitIdsByOrgProductId(anyCollection()))
            .thenReturn(mapOf(orgProductId to pieceId))
        val unitConversionGraph = mock(UnitConversionGraph::class.java)
        `when`(unitConversionGraphFacade.getOrLoad()).thenReturn(unitConversionGraph)
        `when`(unitConversionGraph.getStorageUnitId(pieceId)).thenReturn(storageRootId)
        `when`(unitConversionGraph.getSizeInRoot(pieceId)).thenReturn(1L)
        doAnswer { invocation ->
            invocation.getArgument<Iterable<StockTransferDispatchLineEntity>>(0)
                .forEachIndexed { index, line -> line.referenceNumber = "DL-${index + 1}" }
            invocation.getArgument<Any>(0)
        }.`when`(stockTransferDispatchLineRepository).saveAll(anyIterable<StockTransferDispatchLineEntity>())
        `when`(userQualifier.getUserFullName(userId)).thenReturn("Alice")
        `when`(stockTransferOrderService.updateStatusToDispatched(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DISPATCHED))

        var responseLines: List<ReconciledTransferLine> = emptyList()
        doAnswer { invocation ->
            responseLines = invocation.getArgument(2)
            null
        }.`when`(stockTransferResponseAssembler).buildDispatchOnly(anyNonNull(), anyNonNull(), anyNonNull())

        stockTransferDispatchService.dispatch(orderReferenceNumber)

        val writes = calls(
            entityAdvisoryLock, stockTransferDraftLineRepository, stockTransferDispatchLineRepository,
            stockTransferStockUpdater, stockTransferOrderService, stockTransferDispatchedHandlerForKafka,
            named = setOf(
                "acquire", "deleteByStockTransferDispatchId", "saveAll", "consumeStockForDispatch",
                "setDispatchSummary", "updateStatusToDispatched", "publish"
            )
        )
        assertEquals(
            listOf(
                "acquire", "acquire", "deleteByStockTransferDispatchId", "saveAll", "consumeStockForDispatch",
                "setDispatchSummary", "updateStatusToDispatched", "publish"
            ),
            writes.map { it.method.name }
        )
        assertEquals(LockNamespaces.STOCK_TRANSFER_ORDER, writes[0].arguments[0])
        assertEquals(LockNamespaces.PRODUCT, writes[1].arguments[0])

        val dispatchLine = (writes[3].arguments[0] as List<*>).single() as StockTransferDispatchLineEntity
        assertEquals(orgProductId, dispatchLine.orgProductId)
        assertSameNumber("30", dispatchLine.storageQuantityDispatched)
        assertSameNumber("150", dispatchLine.costDispatched)

        val consumeRequest = (writes[4].arguments[0] as List<*>).single() as StockTransferDispatchLineStockRequest
        assertEquals("DISPATCH-1", consumeRequest.dispatchReference)
        assertEquals("DL-1", consumeRequest.dispatchLineReference)
        assertEquals(1, responseLines.size)
        assertEquals(locationProductId, consumeRequest.locationProductId)

        val summary = writes[5].arguments
        assertEquals(orderReferenceNumber, summary[0])
        assertEquals(1, summary[1])
        assertSameNumber("150", summary[2] as BigDecimal)
        val dispatchedAt = summary[3] as OffsetDateTime
        assertEquals("Alice", summary[4])

        assertEquals(StockTransferStatus.DISPATCHED, dispatchEntity.status)
        assertEquals(dispatchedAt, dispatchEntity.dispatchedAt)
        assertEquals(userId, dispatchEntity.dispatchedById)

        val published = writes[7].arguments
        assertEquals(orderId, published[0])
        assertEquals("DISPATCH-1", published[2])
        assertEquals("loc-source", published[3])
        assertEquals(Money.of(BigDecimal("150.0000")), published[4])
        assertEquals(DateTimes.Local.atOrganizationZone(dispatchedAt), published[5])
    }

    private fun assertSameNumber(expected: String, actual: BigDecimal) =
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")

    @Test
    fun `dispatch takes the order lock before it loads the draft dispatch, so a cancel that won the lock is seen`() {
        `when`(stockTransferOrderDataFetcher.getByReferenceNumber(orderReferenceNumber))
            .thenReturn(order(StockTransferStatus.DRAFT))
        `when`(stockTransferDraftDispatchFetcher.requireDraftDispatch(orderReferenceNumber))
            .thenThrow(LibertyGenericException("Operation only allowed in DRAFT status. Current: CANCELLED"))

        assertThrows(LibertyGenericException::class.java) { stockTransferDispatchService.dispatch(orderReferenceNumber) }

        val inOrder = inOrder(entityAdvisoryLock, stockTransferDraftDispatchFetcher)
        inOrder.verify(entityAdvisoryLock).acquire(LockNamespaces.STOCK_TRANSFER_ORDER, orderId)
        inOrder.verify(stockTransferDraftDispatchFetcher).requireDraftDispatch(orderReferenceNumber)
        verifyNoInteractions(stockTransferStockUpdater, stockTransferDispatchedHandlerForKafka)
    }
}
