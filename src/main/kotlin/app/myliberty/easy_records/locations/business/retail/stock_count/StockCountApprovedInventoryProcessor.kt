package app.myliberty.easy_records.locations.business.retail.stock_count

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.StockAdjustmentCategory
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.StockAdjustmentRepository
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentCreateDto
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentDirection
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentService
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountStatus
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountType
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountUncountedDecision
import app.myliberty.easy_records.messaging.kafka.transaction.events.StockCountApprovedEvent
import app.myliberty.easy_records.messaging.kafka.transaction.processors.InventoryEventProcessor
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockMovementReasonService
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.business.PositiveMoney
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID
import kotlin.reflect.KClass

@Service
class StockCountApprovedInventoryProcessor(
    private val stockCountRepository: StockCountRepository,
    private val stockCountLineRepository: StockCountLineRepository,
    private val stockCountLineReviewRepository: StockCountLineReviewRepository,
    private val stockCountLineReasonRepository: StockCountLineReasonRepository,
    private val stockCountLineSurplusCostRepository: StockCountLineSurplusCostRepository,
    private val stockCountAdjustmentRepository: StockCountAdjustmentRepository,
    private val stockAdjustmentRepository: StockAdjustmentRepository,
    private val stockAdjustmentService: StockAdjustmentService,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val stockMovementReasonService: StockMovementReasonService
) : InventoryEventProcessor<StockCountApprovedEvent> {

    private val log = LoggerFactory.getLogger(StockCountApprovedInventoryProcessor::class.java)

    override val eventType: KClass<StockCountApprovedEvent> = StockCountApprovedEvent::class

    @TransactionalOnLocationSchema(readOnly = true)
    override fun shouldProcess(event: StockCountApprovedEvent): Boolean =
        stockCountRepository.findById(event.stockCountId)
            .map { it.status == StockCountStatus.CLOSING }
            .orElseGet {
                log.warn("Skipping StockCountApprovedEvent: count ${event.stockCountId} not found")
                false
            }

    @TransactionalOnLocationSchema
    override fun handle(event: StockCountApprovedEvent) {
        val stockCount = stockCountRepository.findById(event.stockCountId)
            .orElseThrow { LibertyGenericException("Stock count ${event.stockCountId} not found") }
        if (stockCount.status == StockCountStatus.CLOSED) return
        if (stockCount.status != StockCountStatus.CLOSING) {
            throw LibertyGenericException("Stock count ${stockCount.requiredReference()} must be CLOSING")
        }
        val countType = stockCount.countType ?: event.countType
        val lines = stockCountLineRepository.findByStockCountId(event.stockCountId)
        val countDiscrepancyReasonId = stockMovementReasonService.getAll()
            .firstOrNull { it.code == COUNT_DISCREPANCY_CODE }
            ?.id
            ?: throw LibertyGenericException("The Count Discrepancy stock movement reason is not configured")

        lines.forEach { line ->
            val lineId = requireNotNull(line.id)
            val variance = (line.storageCountedQuantity ?: line.expectedStorageQuantity) - line.expectedStorageQuantity
            if (line.storageCountedQuantity == null) {
                processUncounted(stockCount, lineId, line, countType, countDiscrepancyReasonId)
            } else if (variance.signum() != 0) {
                processCountedVariance(stockCount, lineId, line, variance)
            }
        }

        val requiredSources = lines.sumOf { line ->
            val variance = (line.storageCountedQuantity ?: line.expectedStorageQuantity) - line.expectedStorageQuantity
            when {
                line.storageCountedQuantity == null &&
                    countType == StockCountType.FULL &&
                    line.expectedStorageQuantity.signum() > 0 &&
                    stockCountLineReviewRepository.findByStockCountLineIdAndOverriddenOnIsNull(requireNotNull(line.id))?.decision == StockCountUncountedDecision.ZERO -> 1
                line.storageCountedQuantity != null && variance.signum() != 0 -> stockCountLineReasonRepository.findByStockCountLineId(requireNotNull(line.id)).size
                else -> 0
            }
        }
        val lineIds = lines.mapNotNull { it.id }
        val createdSources = if (lineIds.isEmpty()) {
            0L
        } else {
            stockCountAdjustmentRepository.countByStockCountLineIdIn(lineIds)
        }
        if (createdSources == requiredSources.toLong()) {
            stockCount.status = StockCountStatus.CLOSED
            stockCount.closedOn = DateTimes.Offset.Now.organization()
            stockCountRepository.save(stockCount)
        }
    }

    private fun processUncounted(
        stockCount: StockCountEntity,
        lineId: UUID,
        line: StockCountLineEntity,
        countType: StockCountType,
        reasonId: UUID
    ) {
        if (countType != StockCountType.FULL || line.expectedStorageQuantity.signum() <= 0) return
        val decision = stockCountLineReviewRepository.findByStockCountLineIdAndOverriddenOnIsNull(lineId)
        if (decision?.decision != StockCountUncountedDecision.ZERO) return
        if (stockCountAdjustmentRepository.existsByStockCountLineIdAndStockCountLineReasonIdIsNull(lineId)) return
        val baseUnitId = locationProductDataFetcher.getBaseUnitIds(listOf(line.locationProductId)).getValue(line.locationProductId)
        val response = stockAdjustmentService.adjust(
            StockAdjustmentCreateDto(
                locationProductId = line.locationProductId,
                category = StockAdjustmentCategory.OTHER,
                direction = StockAdjustmentDirection.DECREASE,
                userProvidedQuantity = PositiveUserProvidedQuantity.of(line.expectedStorageQuantity),
                unitId = baseUnitId,
                stockMovementReasonId = reasonId,
                note = note(stockCount)
            )
        )
        saveAssociation(lineId, null, response.referenceNumber)
    }

    private fun processCountedVariance(
        stockCount: StockCountEntity,
        lineId: UUID,
        line: StockCountLineEntity,
        variance: BigDecimal
    ) {
        val reasons = stockCountLineReasonRepository.findByStockCountLineId(lineId)
        reasons.forEach { reason ->
            val reasonId = requireNotNull(reason.id)
            if (stockCountAdjustmentRepository.existsByStockCountLineReasonId(reasonId)) return@forEach
            val surplusCost = if (variance.signum() > 0) {
                stockCountLineSurplusCostRepository.findById(requireNotNull(reason.id)).orElseThrow {
                    LibertyGenericException("A surplus unit cost is required for stock count line reason $reasonId")
                }
            } else null
            val response = stockAdjustmentService.adjust(
                StockAdjustmentCreateDto(
                    locationProductId = line.locationProductId,
                    category = StockAdjustmentCategory.OTHER,
                    direction = if (variance.signum() > 0) StockAdjustmentDirection.INCREASE else StockAdjustmentDirection.DECREASE,
                    userProvidedQuantity = PositiveUserProvidedQuantity.of(reason.userProvidedQuantity),
                    unitId = reason.unitId,
                    stockMovementReasonId = reason.stockMovementReasonId,
                    note = note(stockCount),
                    unitCost = surplusCost?.let { PositiveMoney.of(it.unitCost) }
                ),
                storageUnitsPerUserProvidedUnitOverride = reason.storageUnitsPerUserProvidedUnit
            )
            saveAssociation(lineId, reasonId, response.referenceNumber)
        }
    }

    private fun saveAssociation(lineId: UUID, reasonId: UUID?, referenceNumber: String) {
        val adjustment = stockAdjustmentRepository.findByReferenceNumber(referenceNumber)
            ?: throw LibertyGenericException("Stock adjustment $referenceNumber was not saved")
        stockCountAdjustmentRepository.save(
            StockCountAdjustmentEntity(
                stockCountLineId = lineId,
                stockCountLineReasonId = reasonId,
                stockAdjustmentId = requireNotNull(adjustment.id)
            )
        )
    }

    private fun note(stockCount: StockCountEntity): String = "Stock count ${stockCount.requiredReference()}"

    companion object {
        private const val COUNT_DISCREPANCY_CODE = "CD"
    }
}
