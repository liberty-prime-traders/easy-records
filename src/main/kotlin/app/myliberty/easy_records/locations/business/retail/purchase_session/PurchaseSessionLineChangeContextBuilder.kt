package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductUnitRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Service
import java.util.UUID

data class PurchaseSessionLineChangeContext(
  val productSummariesById: Map<UUID, LocationProductSummaryDto>,
  val storageUnitsPerUserProvidedUnitByLocationProductId: Map<UUID, Long>,
  val newStorageUnitsPerUserProvidedUnitByLineKey: Map<UUID, Long>,
)

@Service
class PurchaseSessionLineChangeContextBuilder(
  private val locationProductService: LocationProductService,
  private val locationProductDataFetcher: LocationProductDataFetcher,
) {

  fun buildContext(
    additions: List<PurchaseSessionLineAddDto>,
    updates: List<PurchaseSessionLineUpdateDto>,
    linesByKey: Map<UUID, PurchaseSessionLine>,
  ): PurchaseSessionLineChangeContext {
    val additionProductIds = additions.map { it.locationProductId }.distinct()
    val productSummariesById = if (additionProductIds.isEmpty()) {
      emptyMap()
    } else {
      locationProductDataFetcher.findSummaryByIds(additionProductIds)
    }
    val hasMissingProduct = additionProductIds.any { productId -> !productSummariesById.containsKey(productId) }
    if (hasMissingProduct) {
      throw PurchaseFailure(
        PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE,
        PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE,
      )
    }
    if (additionProductIds.isNotEmpty()) {
      try {
        locationProductService.guardAllActive(additionProductIds)
      } catch (refusal: LibertyGenericException) {
        throw PurchaseFailure(
          PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE,
          PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE,
        )
      }
    }

    val additionUnitRequests = additions.map { addition ->
      val baseUnitId = productSummariesById.getValue(addition.locationProductId).baseUnitId
      LocationProductUnitRequestDto(addition.locationProductId, addition.unitId ?: baseUnitId)
    }
    val unitChangingUpdates = updates
      .map { update -> update to linesByKey.getValue(update.identity.key()) }
      .filter { (update, line) -> line.unitId != update.unitId }
    val updateUnitRequests = unitChangingUpdates.map { (update, line) ->
      LocationProductUnitRequestDto(line.locationProductId, update.unitId)
    }
    val storageUnitsPerUserProvidedUnitByLocationProductId = try {
      locationProductDataFetcher.getStorageUnitsPerUserProvidedUnit(additionUnitRequests + updateUnitRequests)
    } catch (missingProduct: NoSuchElementException) {
      throw PurchaseFailure(
        PurchaseFailureCode.Line.PRODUCT_UNAVAILABLE,
        PurchaseSessionValidator.PRODUCT_UNAVAILABLE_MESSAGE,
      )
    }
    val newStorageUnitsPerUserProvidedUnitByLineKey = unitChangingUpdates.associate { (update, line) ->
      update.identity.key() to
        storageUnitsPerUserProvidedUnitByLocationProductId.getValue(line.locationProductId)
    }

    return PurchaseSessionLineChangeContext(
      productSummariesById = productSummariesById,
      storageUnitsPerUserProvidedUnitByLocationProductId = storageUnitsPerUserProvidedUnitByLocationProductId,
      newStorageUnitsPerUserProvidedUnitByLineKey = newStorageUnitsPerUserProvidedUnitByLineKey,
    )
  }
}
