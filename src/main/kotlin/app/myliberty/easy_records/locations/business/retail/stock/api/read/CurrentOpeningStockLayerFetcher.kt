package app.myliberty.easy_records.locations.business.retail.stock.api.read

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.stock.StockEntryRepository
import app.myliberty.easy_records.locations.business.retail.stock.StockMovementRepository
import app.myliberty.easy_records.locations.business.retail.stock.api.StockEntryStatus
import app.myliberty.easy_records.organizations.business.retail.stock_item_source.api.StockItemSource
import app.myliberty.easy_records.organizations.business.retail.stock_movement_reason.api.MovementType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service

@Service
@TransactionalOnLocationSchema(readOnly = true)
class CurrentOpeningStockLayerFetcher(
    private val stockEntryRepository: StockEntryRepository,
    private val stockMovementRepository: StockMovementRepository,
) {

    fun findByDocumentReferences(documentReferences: Collection<String>): Map<String, CurrentOpeningStockLayerDto> {
        if (documentReferences.isEmpty()) return emptyMap()
        val currentStockEntries = stockEntryRepository.findCurrentByDocumentReferences(
            documentReferences, StockItemSource.OPENING_STOCK, StockEntryStatus.REPLACED
        )
        val inboundMovementsByStockEntryId = stockMovementRepository
            .findByStockEntryIdInAndMovementType(
                currentStockEntries.map { it.requiredId() }, MovementType.OPENING_STOCK
            )
            .associateBy { it.stockEntryId }
        return currentStockEntries.associate { stockEntry ->
            val documentReference = requireNotNull(stockEntry.documentReference)
            val inboundMovement = inboundMovementsByStockEntryId[stockEntry.id]
                ?: throw LibertyGenericException(
                    "Opening stock layer ${stockEntry.requiredReference()} has no inbound movement."
                )
            documentReference to CurrentOpeningStockLayerDto(
                stockEntryId = stockEntry.requiredId(),
                documentReference = documentReference,
                storageBatchSize = stockEntry.storageBatchSize,
                batchCost = stockEntry.batchCost,
                unitId = inboundMovement.unitId,
                storageUnitsPerUserProvidedUnit = inboundMovement.storageUnitsPerUserProvidedUnit,
            )
        }
    }

    fun requireByDocumentReferences(documentReferences: Collection<String>): Map<String, CurrentOpeningStockLayerDto> {
        val currentLayers = findByDocumentReferences(documentReferences)
        val missingReferences = documentReferences.toSet() - currentLayers.keys
        if (missingReferences.isNotEmpty()) {
            throw LibertyGenericException(
                "Opening stock ${missingReferences.sorted().joinToString()} has no current stock layer."
            )
        }
        return currentLayers
    }

    fun requireByDocumentReference(documentReference: String): CurrentOpeningStockLayerDto =
        requireByDocumentReferences(listOf(documentReference)).getValue(documentReference)
}
