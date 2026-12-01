package app.myliberty.easy_records.locations.business.retail.stock_transfer

import app.myliberty.easy_records.locations.business.retail.stock.api.updater.StockTransferReceiptLineStockRequest
import app.myliberty.easy_records.organizations.business.retail.stock_transfer.api.StockTransferStatus
import app.myliberty.easy_records.util.model.HasCreatorEntity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class StockTransferMapperTest {

    private val dispatchId = UUID.randomUUID()
    private val locationProductId = UUID.randomUUID()
    private val orgProductId = UUID.randomUUID()
    private val unitId = UUID.randomUUID()
    private val createdById = UUID.randomUUID()
    private val createdOn = OffsetDateTime.now()

    private fun <T : HasCreatorEntity> T.withCreator(): T {
        createdById = this@StockTransferMapperTest.createdById
        createdOn = this@StockTransferMapperTest.createdOn
        return this
    }

    @Test
    fun `a dispatch entity maps to its domain dto with its reference and creator`() {
        val entity = StockTransferDispatchEntity("ORD-1", StockTransferStatus.DISPATCHED)
            .also { it.id = dispatchId; it.referenceNumber = "DISPATCH-1"; it.notes = "Van 2" }
            .withCreator()

        val domainDto = entity.toDomainDto()

        assertEquals(dispatchId, domainDto.id)
        assertEquals("DISPATCH-1", domainDto.referenceNumber)
        assertEquals("ORD-1", domainDto.stockTransferOrderRef)
        assertEquals(StockTransferStatus.DISPATCHED, domainDto.status)
        assertEquals("Van 2", domainDto.notes)
        assertEquals(createdById, domainDto.createdById)
        assertEquals(createdOn, domainDto.createdOn)
    }

    @Test
    fun `a draft line entity maps to its domain dto with its quantity and unit`() {
        val entity = StockTransferDraftLineEntity(
            stockTransferDispatchId = dispatchId,
            locationProductId = locationProductId,
            userProvidedQuantity = BigDecimal("3"),
            unitId = unitId,
            storageUnitsPerUserProvidedUnit = 12L
        ).also { it.id = UUID.randomUUID(); it.referenceNumber = "STDRL1" }
            .withCreator()

        val domainDto = entity.toDomainDto()

        assertEquals("STDRL1", domainDto.referenceNumber)
        assertEquals(dispatchId, domainDto.stockTransferDispatchId)
        assertEquals(locationProductId, domainDto.locationProductId)
        assertEquals(0, BigDecimal("3").compareTo(domainDto.userProvidedQuantity))
        assertEquals(unitId, domainDto.unitId)
        assertEquals(12L, domainDto.storageUnitsPerUserProvidedUnit)
        assertEquals(createdById, domainDto.createdById)
    }

    @Test
    fun `a dispatch line entity maps to its domain dto with its costs and stock quantities`() {
        val entity = StockTransferDispatchLineEntity(
            stockTransferDispatchId = dispatchId,
            orgProductId = orgProductId,
            locationProductId = locationProductId,
            wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
            storageQuantityDispatched = BigDecimal("36.0000"),
            unitId = unitId,
            unitCost = BigDecimal("0.2777777778"),
            costDispatched = BigDecimal("10.0000"),
            storageUnitsPerUserProvidedUnit = 18L
        ).also { it.id = UUID.randomUUID(); it.referenceNumber = "DL-1" }
            .withCreator()

        val domainDto = entity.toDomainDto()

        assertEquals("DL-1", domainDto.referenceNumber)
        assertEquals(dispatchId, domainDto.stockTransferDispatchId)
        assertEquals(locationProductId, domainDto.locationProductId)
        assertEquals(0, BigDecimal("2").compareTo(domainDto.wholeLineUserProvidedQuantity))
        assertEquals(0, BigDecimal("36").compareTo(domainDto.storageQuantityDispatched))
        assertEquals(0, BigDecimal("10").compareTo(domainDto.costDispatched))
        assertEquals(18L, domainDto.storageUnitsPerUserProvidedUnit)
        assertEquals(createdOn, domainDto.createdOn)
    }

    @Test
    fun `a receipt entity maps to its domain dto with its order, status and notes`() {
        val receivedById = UUID.randomUUID()
        val entity = StockTransferReceiptEntity(
            stockTransferOrderRef = "ORD-1",
            receivedById = receivedById,
            receivedAt = createdOn,
            status = StockTransferReceiptStatus.PENDING,
            notes = "Checked"
        ).also { it.id = UUID.randomUUID(); it.referenceNumber = "RCP-1" }
            .withCreator()

        val domainDto = entity.toDomainDto()

        assertEquals("RCP-1", domainDto.referenceNumber)
        assertEquals("ORD-1", domainDto.stockTransferOrderRef)
        assertEquals(receivedById, domainDto.receivedById)
        assertEquals(StockTransferReceiptStatus.PENDING, domainDto.status)
        assertEquals("Checked", domainDto.notes)
    }

    @Test
    fun `a receipt line entity maps to its domain dto with the dispatch line it confirms`() {
        val receiptId = UUID.randomUUID()
        val entity = StockTransferReceiptLineEntity(
            stockTransferReceiptId = receiptId,
            stockTransferDispatchLineRef = "DL-1",
            locationProductId = locationProductId,
            storageQuantityReceived = BigDecimal("36.0000")
        ).also { it.id = UUID.randomUUID(); it.referenceNumber = "RCL-1" }
            .withCreator()

        val domainDto = entity.toDomainDto()

        assertEquals("RCL-1", domainDto.referenceNumber)
        assertEquals(receiptId, domainDto.stockTransferReceiptId)
        assertEquals("DL-1", domainDto.stockTransferDispatchLineRef)
        assertEquals(0, BigDecimal("36").compareTo(domainDto.storageQuantityReceived))
    }

    @Test
    fun `a dispatch line becomes the stock request that receiving it posts`() {
        val unitIdForRequest = UUID.randomUUID()
        val entity = StockTransferDispatchLineEntity(
            stockTransferDispatchId = dispatchId,
            orgProductId = orgProductId,
            locationProductId = locationProductId,
            wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
            storageQuantityDispatched = BigDecimal("36.0000"),
            unitId = unitIdForRequest,
            unitCost = BigDecimal("0.2777777778"),
            costDispatched = BigDecimal("10.0000"),
            storageUnitsPerUserProvidedUnit = 18L
        ).also { it.referenceNumber = "DL-1" }

        assertEquals(
            StockTransferReceiptLineStockRequest(
                dispatchLineReferenceNumber = "DL-1",
                orgProductId = orgProductId,
                wholeLineUserProvidedQuantity = BigDecimal("2.0000"),
                storageQuantityDispatched = BigDecimal("36.0000"),
                costDispatched = BigDecimal("10.0000"),
                unitId = unitIdForRequest,
                storageUnitsPerUserProvidedUnit = 18L
            ),
            entity.toReceiptLineStockRequest()
        )
    }
}
