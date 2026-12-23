package app.myliberty.easy_records.locations.business.retail.stock_count.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.read.StockBalanceFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.FifoTakePlanner
import app.myliberty.easy_records.locations.business.retail.stock.api.fifo.StockEntryFifoDto
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineEntity
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReasonRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineReviewRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountLineSurplusCostRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountRepository
import app.myliberty.easy_records.locations.business.retail.stock_reservation.api.StockReserver
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.business.Decimals
import app.myliberty.easy_records.util.business.mappers.UserQualifier
import app.myliberty.easy_records.util.quantity.ExactQuantity
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
@TransactionalOnLocationSchema
class StockCountService(
    private val stockCountRepository: StockCountRepository,
    private val stockCountLineRepository: StockCountLineRepository,
    private val stockCountLineReasonRepository: StockCountLineReasonRepository,
    private val stockCountLineReviewRepository: StockCountLineReviewRepository,
    private val stockCountLineSurplusCostRepository: StockCountLineSurplusCostRepository,
    private val locationProductDataFetcher: LocationProductDataFetcher,
    private val stockBalanceFetcher: StockBalanceFetcher,
    private val stockReserver: StockReserver,
    private val userQualifier: UserQualifier
) {

    fun create(stockCountCreateDto: StockCountCreateDto): StockCountResponseDto {
        DateTimes.Local.requireNotInFuture(stockCountCreateDto.countDate, "Stock count date")
        return toResponse(stockCountRepository.save(StockCountEntity(
            countDate = stockCountCreateDto.countDate,
            blind = stockCountCreateDto.blind
        )))
    }

    fun updateDraft(stockCountId: UUID, updateDto: StockCountCreateDto): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.DRAFT)
        DateTimes.Local.requireNotInFuture(updateDto.countDate, "Stock count date")
        stockCount.countDate = updateDto.countDate
        stockCount.blind = updateDto.blind
        return toResponse(stockCountRepository.save(stockCount))
    }

    fun start(stockCountId: UUID): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.DRAFT)
        val activeProductSummaries = locationProductDataFetcher.findAllActiveSummaries()
        val locationProductIds = activeProductSummaries.map { it.id }
        if (stockReserver.hasReservations()) {
            throw LibertyGenericException("Clear open stock reservations before starting a stock count")
        }
        val existingPendingCount = stockCountRepository.findByStatusIn(
            setOf(StockCountStatus.OPEN, StockCountStatus.REVIEW, StockCountStatus.CLOSING)
        ).firstOrNull()
        if (existingPendingCount != null && existingPendingCount.id != stockCountId) {
            throw LibertyGenericException("Only one stock count may be open at a location")
        }
        val balancesByProductId = stockBalanceFetcher.getLatestBalances(locationProductIds)
        stockCountLineRepository.saveAll(activeProductSummaries.map { product ->
            StockCountLineEntity(
                stockCountId = stockCountId,
                locationProductId = product.id,
                expectedStorageQuantity = balancesByProductId.getValue(product.id)
            )
        })
        stockCount.status = StockCountStatus.OPEN
        stockCount.startedOn = DateTimes.Offset.Now.organization()
        stockCount.startedById = SessionContextProvider.getUserId()
        return toResponse(stockCountRepository.save(stockCount))
    }

    fun updateLine(stockCountId: UUID, stockCountLineId: UUID, updateDto: StockCountLineUpdateDto): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.OPEN)
        val line = stockCountLineRepository.findById(stockCountLineId)
            .orElseThrow { LibertyGenericException("Stock count line $stockCountLineId not found") }
        if (line.stockCountId != stockCountId) throw LibertyGenericException("Stock count line does not belong to the count")
        val countedFields = listOf(
            updateDto.userProvidedQuantity,
            updateDto.unitId,
            updateDto.storageUnitsPerUserProvidedUnit,
            updateDto.storageCountedQuantity
        )
        val allFieldsEmpty = countedFields.all { it == null }
        val allFieldsPresent = countedFields.all { it != null }
        if (!allFieldsEmpty && !allFieldsPresent) {
            throw LibertyGenericException("Counted quantity, unit, ratio, and storage quantity must be provided together")
        }
        if (updateDto.storageUnitsPerUserProvidedUnit != null && updateDto.storageUnitsPerUserProvidedUnit < 1) {
            throw LibertyGenericException("Storage unit ratio must be at least one")
        }
        line.userProvidedQuantity = updateDto.userProvidedQuantity
        line.unitId = updateDto.unitId
        line.storageUnitsPerUserProvidedUnit = updateDto.storageUnitsPerUserProvidedUnit
        line.storageCountedQuantity = updateDto.storageCountedQuantity
        stockCountLineRepository.save(line)
        return toResponse(stockCount)
    }

    fun updateBlind(stockCountId: UUID, blind: Boolean): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.OPEN)
        stockCount.blind = blind
        return toResponse(stockCountRepository.save(stockCount))
    }

    fun close(stockCountId: UUID): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.OPEN)
        stockCount.status = StockCountStatus.REVIEW
        stockCount.reviewedOn = DateTimes.Offset.Now.organization()
        return toResponse(stockCountRepository.save(stockCount))
    }

    fun sendBack(stockCountId: UUID): StockCountResponseDto {
        val stockCount = getEntity(stockCountId)
        guardStatus(stockCount, StockCountStatus.REVIEW)
        stockCount.status = StockCountStatus.OPEN
        return toResponse(stockCountRepository.save(stockCount))
    }

    @TransactionalOnLocationSchema(readOnly = true)
    fun getById(stockCountId: UUID): StockCountResponseDto = toResponse(getEntity(stockCountId))

    @TransactionalOnLocationSchema(readOnly = true)
    fun isStockWriteFrozen(): Boolean = stockCountRepository.findByStatusIn(
        setOf(StockCountStatus.OPEN, StockCountStatus.REVIEW, StockCountStatus.CLOSING)
    ).isNotEmpty()

    private fun getEntity(stockCountId: UUID): StockCountEntity = stockCountRepository.findById(stockCountId)
        .orElseThrow { LibertyGenericException("Stock count $stockCountId not found") }

    private fun guardStatus(stockCount: StockCountEntity, expectedStatus: StockCountStatus) {
        if (stockCount.status != expectedStatus) {
            throw LibertyGenericException("Stock count ${stockCount.requiredReference()} must be ${expectedStatus.name}")
        }
    }

    internal fun toResponse(stockCount: StockCountEntity): StockCountResponseDto {
        val lines = stockCountLineRepository.findByStockCountId(requireNotNull(stockCount.id))
        val lineIds = lines.mapNotNull { it.id }
        val reasonsByLineId = stockCountLineReasonRepository.findByStockCountLineIdIn(lineIds)
            .groupBy { it.stockCountLineId }
        val decisionsByLineId = stockCountLineReviewRepository.findByStockCountLineIdIn(lineIds)
            .filter { it.overriddenOn == null }
            .associateBy { it.stockCountLineId }
        val surplusCostByReasonId = stockCountLineSurplusCostRepository
            .findAllById(reasonsByLineId.values.flatten().mapNotNull { it.id })
            .associateBy { it.id }
        val fifoEntriesByProductId = if (stockCount.status == StockCountStatus.REVIEW) {
            stockBalanceFetcher.getFifoEntriesByProduct(lines.map { it.locationProductId }.distinct())
        } else {
            emptyMap()
        }
        val fifoValuationsByLineId = if (stockCount.status == StockCountStatus.REVIEW) {
            lines.associate { line ->
                requireNotNull(line.id) to fifoValuation(line, fifoEntriesByProductId[line.locationProductId].orEmpty())
            }
        } else {
            emptyMap()
        }
        val varianceStorageQuantity = lines.sumOf { line ->
            (line.storageCountedQuantity ?: line.expectedStorageQuantity) - line.expectedStorageQuantity
        }
        val hidesExpected = stockCount.blind && stockCount.status == StockCountStatus.OPEN
        val varianceLineCount = lines.count { line ->
            line.storageCountedQuantity?.let { countedQuantity ->
                countedQuantity.compareTo(line.expectedStorageQuantity) != 0
            } == true
        }
        val uncountedLines = lines.filter { it.storageCountedQuantity == null }
        val uncountedZeroStockLineCount = uncountedLines.count { it.expectedStorageQuantity.signum() <= 0 }
        val uncountedHasStockLineCount = uncountedLines.count { it.expectedStorageQuantity.signum() > 0 }
        return StockCountResponseDto(
            id = requireNotNull(stockCount.id),
            referenceNumber = stockCount.requiredReference(),
            status = stockCount.status,
            countDate = stockCount.countDate,
            blind = stockCount.blind,
            countType = stockCount.countType,
            startedOn = stockCount.startedOn,
            startedBy = stockCount.startedById?.let { userQualifier.getUserFullName(it) },
            reviewedOn = stockCount.reviewedOn,
            closedOn = stockCount.closedOn,
            lineCount = lines.size,
            countedLineCount = lines.count { it.storageCountedQuantity != null },
            uncountedZeroStockLineCount = uncountedZeroStockLineCount,
            uncountedHasStockLineCount = uncountedHasStockLineCount,
            varianceStorageQuantity = varianceStorageQuantity.takeUnless { hidesExpected },
            varianceLineCount = varianceLineCount.takeUnless { hidesExpected },
            lines = lines.map { line ->
                val lineId = requireNotNull(line.id)
                StockCountLineResponseDto(
                    id = lineId,
                    locationProductId = line.locationProductId,
                    expectedStorageQuantity = line.expectedStorageQuantity.takeUnless { hidesExpected },
                    userProvidedQuantity = line.userProvidedQuantity,
                    unitId = line.unitId,
                    storageUnitsPerUserProvidedUnit = line.storageUnitsPerUserProvidedUnit,
                    storageCountedQuantity = line.storageCountedQuantity,
                    reasons = reasonsByLineId[lineId].orEmpty()
                        .sortedBy { it.createdOn }
                        .map { reason ->
                            StockCountLineReasonResponseDto(
                                id = requireNotNull(reason.id),
                                stockMovementReasonId = reason.stockMovementReasonId,
                                userProvidedQuantity = reason.userProvidedQuantity,
                                unitId = reason.unitId,
                                storageUnitsPerUserProvidedUnit = reason.storageUnitsPerUserProvidedUnit,
                                storageQuantity = reason.storageQuantity,
                                surplusCost = reason.id?.let { surplusCostByReasonId[it] }?.unitCost
                            )
                        },
                    decision = decisionsByLineId[lineId]?.decision,
                    fifoUnitCost = fifoValuationsByLineId[lineId]?.unitCost,
                    fifoValueChange = fifoValuationsByLineId[lineId]?.valueChange
                )
            }
        )
    }

    private fun fifoValuation(
        line: StockCountLineEntity,
        entries: List<StockEntryFifoDto>
    ): StockCountFifoValuation {
        val quantityChange = line.storageCountedQuantity?.subtract(line.expectedStorageQuantity)
            ?: line.expectedStorageQuantity.negate()
        if (quantityChange.signum() > 0) {
            val unitCost = entries.lastOrNull()?.unitCost ?: return StockCountFifoValuation(null, null)
            return StockCountFifoValuation(unitCost, unitCost.multiply(quantityChange))
        }
        if (quantityChange.signum() == 0) return StockCountFifoValuation(null, BigDecimal.ZERO)

        val quantityToConsume = quantityChange.abs()
        val plannedTakes = FifoTakePlanner.planTakes(
            entries.map { it.fifoLayer },
            ExactQuantity.ofStorage(quantityToConsume)
        )
        val consumedQuantity = plannedTakes.fold(BigDecimal.ZERO) { total, take ->
            total + take.storageQuantity.toStorageQuantity()
        }
        if (consumedQuantity.compareTo(quantityToConsume) != 0) return StockCountFifoValuation(null, null)
        val consumedCost = plannedTakes.fold(BigDecimal.ZERO) { total, take -> total + take.movedCost }
        return StockCountFifoValuation(Decimals.MoneyScale.divide(consumedCost, consumedQuantity), consumedCost.negate())
    }
}

private data class StockCountFifoValuation(
    val unitCost: BigDecimal?,
    val valueChange: BigDecimal?
)
