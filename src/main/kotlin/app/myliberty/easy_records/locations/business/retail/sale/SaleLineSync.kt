package app.myliberty.easy_records.locations.business.retail.sale

import app.myliberty.easy_records.locations.business.retail.sale.api.SaleSaveRequest
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleLineSaveRequest
import app.myliberty.easy_records.locations.business.retail.sale_adjustment.api.PersistedSaleLine
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import java.util.UUID

object SaleLineSync {

    data class Result(
        val saleLineIdsByClientKey: Map<UUID, UUID>,
        val persistedSaleLines: List<SaleLineEntity>,
    ) {
        fun toPersistedSaleLines(): List<PersistedSaleLine> = persistedSaleLines.map { saleLineEntity ->
            PersistedSaleLine(
                id = saleLineEntity.requiredId(),
                locationProductId = saleLineEntity.locationProductId,
                userProvidedQuantity = saleLineEntity.userProvidedQuantity,
                lineTotal = saleLineEntity.lineTotal,
            )
        }
    }

    fun sync(saleEntity: SaleEntity, saleSaveRequest: SaleSaveRequest, saleLineRepository: SaleLineRepository): Result {
        val saleId = saleEntity.requiredId()
        val existingSaleLinesById = saleLineRepository.findBySaleId(saleId).associateBy { it.requiredId() }
        val incomingSaleLineIds = saleSaveRequest.saleLines.mapNotNull { it.existingId }.toHashSet()
        val saleLineIdsToDelete = existingSaleLinesById.keys - incomingSaleLineIds
        if (saleLineIdsToDelete.isNotEmpty()) {
            saleLineRepository.deleteAllById(saleLineIdsToDelete)
        }

        val saleLinesToPersist = mutableListOf<SaleLineEntity>()
        val saleLineIdsByClientKey = mutableMapOf<UUID, UUID>()
        saleSaveRequest.saleLines.forEach { saleLineSaveRequest ->
            val saleLineEntity = if (saleLineSaveRequest.existingId != null) {
                existingSaleLinesById[saleLineSaveRequest.existingId]?.also { existingSaleLineEntity ->
                    existingSaleLineEntity.locationProductId = saleLineSaveRequest.locationProductId
                    existingSaleLineEntity.userProvidedQuantity = saleLineSaveRequest.userProvidedQuantity
                    existingSaleLineEntity.unitId = saleLineSaveRequest.unitId
                    existingSaleLineEntity.lineTotal = saleLineSaveRequest.lineTotal
                    existingSaleLineEntity.defaultSalePrice = saleLineSaveRequest.defaultSalePrice
                    existingSaleLineEntity.storageUnitsPerUserProvidedUnit = saleLineSaveRequest.storageUnitsPerUserProvidedUnit
                } ?: throw SaleFailure(
                    SaleFailureCode.Line.LINE_NO_LONGER_EXISTS,
                    "Sale line ${saleLineSaveRequest.existingId} no longer exists"
                )
            } else {
                saleLineSaveRequest.toEntity(saleId)
            }
            saleLinesToPersist.add(saleLineEntity)
        }
        val savedSaleLines = saleLineRepository.saveAll(saleLinesToPersist)
        savedSaleLines.forEachIndexed { saleLineIndex, savedSaleLineEntity ->
            saleLineIdsByClientKey[saleSaveRequest.saleLines[saleLineIndex].clientKey] =
                savedSaleLineEntity.requiredId()
        }
        return Result(saleLineIdsByClientKey, savedSaleLines.toList())
    }

    private fun SaleLineSaveRequest.toEntity(saleId: UUID) = SaleLineEntity(
        saleId = saleId,
        locationProductId = locationProductId,
        userProvidedQuantity = userProvidedQuantity,
        unitId = unitId,
        lineTotal = lineTotal,
        defaultSalePrice = defaultSalePrice,
        storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
    )
}
