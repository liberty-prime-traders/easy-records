package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.opening_stock.OpeningStockRepository
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerDto
import app.myliberty.easy_records.locations.business.retail.stock.api.read.CurrentOpeningStockLayerFetcher
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.util.quantity.ExactQuantity
import org.springframework.stereotype.Component
import java.util.UUID


@Component
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockAmountsFetcher(
    private val openingStockRepository: OpeningStockRepository,
    private val currentOpeningStockLayerFetcher: CurrentOpeningStockLayerFetcher,
    private val quantityBreakdownFactory: QuantityBreakdownFactory,
) {

    fun getCurrentByProductId(baseUnitIdsByProductId: Map<UUID, UUID>): Map<UUID, OpeningStockCurrentDto> {
        if (baseUnitIdsByProductId.isEmpty()) return emptyMap()
        val breakdownsByBaseUnitId = quantityBreakdownFactory.forBaseUnits(baseUnitIdsByProductId.values)
        return currentLayersByProductId(baseUnitIdsByProductId.keys).mapValues { (locationProductId, current) ->
            val quantityBreakdown = breakdownsByBaseUnitId.getValue(baseUnitIdsByProductId.getValue(locationProductId))
            OpeningStockCurrentDto(
                openingStockId = current.openingStockId,
                breakdown = quantityBreakdown.render(ExactQuantity.ofStorage(current.layer.storageBatchSize)),
                totalCost = current.layer.batchCost,
            )
        }
    }

    private class OpeningStockWithLayer(val openingStockId: UUID, val layer: CurrentOpeningStockLayerDto)

    private fun currentLayersByProductId(locationProductIds: Collection<UUID>): Map<UUID, OpeningStockWithLayer> {
        if (locationProductIds.isEmpty()) return emptyMap()
        val openingStocks = openingStockRepository.findByLocationProductIdIn(locationProductIds)
        val currentLayers = currentOpeningStockLayerFetcher.requireByDocumentReferences(
            openingStocks.map { it.requiredReference() }
        )
        return openingStocks.associate {
            it.locationProductId to OpeningStockWithLayer(
                it.requiredId(), currentLayers.getValue(it.requiredReference())
            )
        }
    }
}
