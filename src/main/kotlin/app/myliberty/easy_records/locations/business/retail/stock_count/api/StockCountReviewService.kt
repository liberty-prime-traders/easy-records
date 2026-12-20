package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountApprovedHandlerForKafka
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReasonEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReasonRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReviewEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReviewRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineSurplusCostEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineSurplusCostRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountRepository
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockDirection
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.StockMovementReasonService
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class StockCountReviewService(
    private val stockCountRepository: StockCountRepository,
    private val stockCountLineRepository: StockCountLineRepository,
    private val stockCountLineReviewRepository: StockCountLineReviewRepository,
    private val stockCountLineReasonRepository: StockCountLineReasonRepository,
    private val stockCountLineSurplusCostRepository: StockCountLineSurplusCostRepository,
    private val stockMovementReasonService: StockMovementReasonService,
    private val stockCountService: StockCountService,
    private val stockCountApprovedHandlerForKafka: StockCountApprovedHandlerForKafka
) {

    fun decideLine(
        stockCountId: UUID,
        stockCountLineId: UUID,
        reviewDto: StockCountLineReviewDto
    ): StockCountResponseDto {
        val stockCount = getReviewCount(stockCountId)
        val line = getLine(stockCount, stockCountLineId)
        stockCountLineReviewRepository.findByStockCountLineIdAndOverriddenOnIsNull(stockCountLineId)
            ?.also { it.overriddenOn = DateTimes.Offset.Now.organization() }
        stockCountLineReviewRepository.save(
            StockCountLineReviewEntity(
                stockCountLineId = stockCountLineId,
                decision = reviewDto.decision
            )
        )
        return stockCountService.toResponse(stockCount)
    }

    fun addReasonSplit(
        stockCountId: UUID,
        stockCountLineId: UUID,
        splitDto: StockCountLineReasonSplitDto
    ): StockCountResponseDto {
        val stockCount = getReviewCount(stockCountId)
        val line = getLine(stockCount, stockCountLineId)
        guardPositive(splitDto.userProvidedQuantity, "User-provided quantity")
        guardPositive(splitDto.storageQuantity, "Storage quantity")
        if (splitDto.storageUnitsPerUserProvidedUnit < 1) {
            throw LibertyGenericException("Storage unit ratio must be at least one")
        }
        val expectedStorageQuantity = splitDto.userProvidedQuantity.multiply(
            BigDecimal.valueOf(splitDto.storageUnitsPerUserProvidedUnit)
        )
        if (expectedStorageQuantity.compareTo(splitDto.storageQuantity) != 0) {
            throw LibertyGenericException("Storage quantity must match the user-provided quantity and unit ratio")
        }
        val variance = variance(line)
        if (variance.compareTo(BigDecimal.ZERO) == 0) {
            throw LibertyGenericException("A zero-variance line cannot have a reason split")
        }
        stockMovementReasonService.guardReason(
            MovementType.stockAdjustmentFor(
                if (variance.signum() > 0) StockDirection.INCREASE else StockDirection.DECREASE
            ),
            splitDto.stockMovementReasonId
        )
        stockCountLineReasonRepository.save(
            StockCountLineReasonEntity(
                stockCountLineId = stockCountLineId,
                stockMovementReasonId = splitDto.stockMovementReasonId,
                userProvidedQuantity = splitDto.userProvidedQuantity,
                unitId = splitDto.unitId,
                storageUnitsPerUserProvidedUnit = splitDto.storageUnitsPerUserProvidedUnit,
                storageQuantity = splitDto.storageQuantity
            )
        )
        return stockCountService.toResponse(stockCount)
    }

    fun deleteReasonSplit(stockCountId: UUID, stockCountLineId: UUID, reasonId: UUID): StockCountResponseDto {
        val stockCount = getReviewCount(stockCountId)
        getLine(stockCount, stockCountLineId)
        val reason = stockCountLineReasonRepository.findById(reasonId)
            .orElseThrow { LibertyGenericException("Stock count line reason $reasonId not found") }
        if (reason.stockCountLineId != stockCountLineId) {
            throw LibertyGenericException("Stock count line reason does not belong to the line")
        }
        stockCountLineSurplusCostRepository.deleteById(reasonId)
        stockCountLineReasonRepository.delete(reason)
        return stockCountService.toResponse(stockCount)
    }

    fun saveSurplusCost(
        stockCountId: UUID,
        stockCountLineId: UUID,
        reasonId: UUID,
        costDto: StockCountLineSurplusCostDto
    ): StockCountResponseDto {
        val stockCount = getReviewCount(stockCountId)
        val line = getLine(stockCount, stockCountLineId)
        if (variance(line) <= BigDecimal.ZERO) {
            throw LibertyGenericException("Surplus cost is only allowed for a surplus line")
        }
        guardPositive(costDto.unitCost, "Unit cost")
        if (costDto.storageUnitsPerUserProvidedUnit < 1) {
            throw LibertyGenericException("Storage unit ratio must be at least one")
        }
        val reason = stockCountLineReasonRepository.findById(reasonId)
            .orElseThrow { LibertyGenericException("Stock count line reason $reasonId not found") }
        if (reason.stockCountLineId != stockCountLineId) {
            throw LibertyGenericException("Stock count line reason does not belong to the line")
        }
        if (costDto.unitId != reason.unitId || costDto.storageUnitsPerUserProvidedUnit != reason.storageUnitsPerUserProvidedUnit) {
            throw LibertyGenericException("Surplus cost unit must match the reason split unit")
        }
        stockCountLineSurplusCostRepository.save(
            StockCountLineSurplusCostEntity(
                unitCost = costDto.unitCost,
                unitId = costDto.unitId,
                storageUnitsPerUserProvidedUnit = costDto.storageUnitsPerUserProvidedUnit
            ).also { it.id = reasonId }
        )
        return stockCountService.toResponse(stockCount)
    }

    fun approve(stockCountId: UUID, approvalDto: StockCountApprovalDto): StockCountResponseDto {
        val stockCount = getReviewCount(stockCountId)
        val lines = stockCountLineRepository.findByStockCountId(stockCountId)
        val activeDecisions = stockCountLineReviewRepository.findAll()
            .filter { it.stockCountLineId in lines.mapNotNull { line -> line.id }.toSet() && it.overriddenOn == null }
            .associateBy { it.stockCountLineId }
        val reasonsByLineId = stockCountLineReasonRepository.findAll()
            .filter { it.stockCountLineId in lines.mapNotNull { line -> line.id }.toSet() }
            .groupBy { it.stockCountLineId }

        lines.forEach { line ->
            val lineId = requireNotNull(line.id)
            val countedQuantity = line.storageCountedQuantity
            if (countedQuantity == null) {
                if (approvalDto.countType == StockCountType.FULL && activeDecisions[lineId] == null) {
                    throw LibertyGenericException("Every uncounted line needs a review decision for a FULL count")
                }
                return@forEach
            }
            val variance = countedQuantity - line.expectedStorageQuantity
            val reasons = reasonsByLineId[lineId].orEmpty()
            val reasonTotal = reasons.fold(BigDecimal.ZERO) { total, reason -> total + reason.storageQuantity }
            if (variance.signum() == 0 && reasons.isNotEmpty()) {
                throw LibertyGenericException("A zero-variance line cannot have reason splits")
            }
            if (variance.signum() != 0 && reasonTotal.compareTo(variance.abs()) != 0) {
                throw LibertyGenericException("Reason splits must equal the absolute line variance")
            }
            if (variance.signum() > 0 && reasons.any { stockCountLineSurplusCostRepository.findById(requireNotNull(it.id)).isEmpty }) {
                throw LibertyGenericException("Every surplus reason split must have a unit cost")
            }
        }

        stockCount.countType = approvalDto.countType
        stockCount.status = StockCountStatus.CLOSING
        stockCountRepository.save(stockCount)
        stockCountApprovedHandlerForKafka.publish(stockCount, approvalDto.countType)
        return stockCountService.toResponse(stockCount)
    }

    private fun getReviewCount(stockCountId: UUID): StockCountEntity {
        val stockCount = stockCountRepository.findById(stockCountId)
            .orElseThrow { LibertyGenericException("Stock count $stockCountId not found") }
        if (stockCount.status != StockCountStatus.REVIEW) {
            throw LibertyGenericException("Stock count ${stockCount.requiredReference()} must be REVIEW")
        }
        return stockCount
    }

    private fun getLine(stockCount: StockCountEntity, stockCountLineId: UUID): StockCountLineEntity {
        val line = stockCountLineRepository.findById(stockCountLineId)
            .orElseThrow { LibertyGenericException("Stock count line $stockCountLineId not found") }
        if (line.stockCountId != stockCount.id) {
            throw LibertyGenericException("Stock count line does not belong to the count")
        }
        return line
    }

    private fun variance(line: StockCountLineEntity): BigDecimal =
        (line.storageCountedQuantity ?: BigDecimal.ZERO) - line.expectedStorageQuantity

    private fun guardPositive(value: BigDecimal, label: String) {
        if (value <= BigDecimal.ZERO) throw LibertyGenericException("$label must be greater than zero")
    }
}
