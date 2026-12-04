package app.myliberty.easy_records.locations.business.retail.location_product

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductResponseDto
import app.myliberty.easy_records.locations.business.retail.opening_stock.api.OpeningStockAmountsFetcher
import app.myliberty.easy_records.locations.business.retail.stock.api.read.StockBalanceFetcher
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.QuantityBreakdownFactory
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraphFacade
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.util.quantity.BaseUnitDisplay
import app.myliberty.easy_records.util.quantity.ExactQuantity
import org.springframework.stereotype.Component
import java.math.RoundingMode

@Component
class LocationProductEnricher(
    private val locationProductMapper: LocationProductMapper,
    private val unitValueFetcher: UnitValueFetcher,
    private val stockBalanceFetcher: StockBalanceFetcher,
    private val openingStockAmountsFetcher: OpeningStockAmountsFetcher,
    private val quantityBreakdownFactory: QuantityBreakdownFactory,
    private val unitConversionGraphFacade: UnitConversionGraphFacade
) {

    fun convertToResponseDto(dtos: List<LocationProductDto>): List<LocationProductResponseDto> {
        val unitNamesById = unitValueFetcher.getUnitNamesById()
        val productIds = dtos.map { it.id }
        val balances = stockBalanceFetcher.getLatestBalances(productIds)
        val currentOpeningStocks = openingStockAmountsFetcher.getCurrentByProductId(
            dtos.associate { it.id to it.baseUnitId }
        )
        val breakdownByBaseUnitId = quantityBreakdownFactory.forBaseUnits(dtos.map { it.baseUnitId })
        val unitConversionGraph = unitConversionGraphFacade.getOrLoad()
        return dtos.map {
            val storageUnitsPerBaseUnit = unitConversionGraph.getSizeInRoot(it.baseUnitId)
            val quantityBreakdown = breakdownByBaseUnitId.getValue(it.baseUnitId)
            locationProductMapper.toResponseDto(
                it,
                LocationProductContext(
                    unitName = unitNamesById.getValue(it.baseUnitId),
                    balance = BaseUnitDisplay.storageQuantityInBaseUnit(balances.getValue(it.id), storageUnitsPerBaseUnit, RoundingMode.DOWN),
                    balanceBreakdown = quantityBreakdown.render(ExactQuantity.ofStorage(balances.getValue(it.id))),
                    openingStockBreakdown = currentOpeningStocks[it.id]?.breakdown,
                    openingStockId = currentOpeningStocks[it.id]?.openingStockId,
                    openingStockTotalCost = currentOpeningStocks[it.id]?.totalCost
                )
            )
        }
    }
}
