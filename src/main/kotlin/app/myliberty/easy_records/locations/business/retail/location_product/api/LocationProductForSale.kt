package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.configuration.serializer.StripZeroesAndRound
import com.fasterxml.jackson.annotation.JsonUnwrapped
import com.fasterxml.jackson.databind.annotation.JsonSerialize
import java.math.BigDecimal

data class LocationProductForSale(
    @field:JsonUnwrapped
    val locationProductWithAvailability: LocationProductWithAvailability,
    @field:JsonSerialize(using = StripZeroesAndRound::class)
    val defaultSalePrice: BigDecimal,
)
