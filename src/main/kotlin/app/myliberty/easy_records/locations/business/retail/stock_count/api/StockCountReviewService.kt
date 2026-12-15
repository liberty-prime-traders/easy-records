package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock_adjustment.api.StockAdjustmentDirection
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
    private val stockCountService: StockCountService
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
        val variance = variance(line)
        if (variance.compareTo(BigDecimal.ZERO) == 0) {
            throw LibertyGenericException("A zero-variance line cannot have a reason split")
        }
        stockMovementReasonService.guardReason(
            if (variance.signum() > 0) {
                StockAdjustmentDirection.INCREASE.movementType
            } else {
                StockAdjustmentDirection.DECREASE.movementType
            },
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
        guardNonNegative(costDto.unitCost, "Unit cost")
        if (costDto.storageUnitsPerUserProvidedUnit < 1) {
            throw LibertyGenericException("Storage unit ratio must be at least one")
        }
        val reason = stockCountLineReasonRepository.findById(reasonId)
            .orElseThrow { LibertyGenericException("Stock count line reason $reasonId not found") }
        if (reason.stockCountLineId != stockCountLineId) {
            throw LibertyGenericException("Stock count line reason does not belong to the line")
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

    private fun guardNonNegative(value: BigDecimal, label: String) {
        if (value < BigDecimal.ZERO) throw LibertyGenericException("$label must not be negative")
    }
}
