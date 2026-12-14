package app.myliberty.easy_records.locations.business.retail.location_product

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductForPurchaseDto
import app.myliberty.easy_records.util.business.MoneyDisplay
import java.math.BigDecimal

object LocationProductForPurchaseAssembler {

    fun assemble(activeProducts: List<LocationProductDto>): List<LocationProductForPurchaseDto> {
        return activeProducts.map { locationProductDto ->
            LocationProductForPurchaseDto(
                id = locationProductDto.id,
                orgProductId = locationProductDto.orgProductId,
                referenceNumber = locationProductDto.referenceNumber,
                productName = locationProductDto.productName,
                productGroupName = locationProductDto.productGroupName,
                baseUnitId = locationProductDto.baseUnitId,
                lastPurchasePrice = MoneyDisplay.of(locationProductDto.lastPurchasePrice ?: BigDecimal.ZERO),
            )
        }
    }
}
