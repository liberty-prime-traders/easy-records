package app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto

import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

data class PurchaseSessionStartDto(
  val supplierId: UUID? = null,
  val purchaseId: UUID? = null,
  val copyFromPurchaseId: UUID? = null,
) {

  init {
    val providedSources = listOfNotNull(supplierId, purchaseId, copyFromPurchaseId)
    if (providedSources.size != 1) {
      throw LibertyGenericException(
        "Provide exactly one of supplierId, purchaseId or copyFromPurchaseId when starting a purchase session"
      )
    }
  }
}

data class PurchaseSessionHeaderUpdateDto(
  val supplierId: UUID? = null,
  val notes: Optional<String>? = null,
  val dateOrdered: Optional<OffsetDateTime>? = null,
  val orderedById: Optional<UUID>? = null,
)

data class PurchaseSessionLineAddDto(
  val locationProductId: UUID,
  @param:JsonProperty("quantityOrdered")
  val userProvidedQuantityOrdered: PositiveUserProvidedQuantity,
  val unitId: UUID? = null,
  val unitCost: Money? = null,
)

data class PurchaseSessionLineUpdateDto(
  val identity: PurchaseSessionLineIdentity,
  @param:JsonProperty("quantityOrdered")
  val userProvidedQuantityOrdered: PositiveUserProvidedQuantity,
  val unitId: UUID,
  val unitCost: Money,
)

data class PurchaseSessionLineRequestDto(
  val additions: List<PurchaseSessionLineAddDto> = emptyList(),
  val updates: List<PurchaseSessionLineUpdateDto> = emptyList(),
  val removals: List<PurchaseSessionLineIdentity> = emptyList(),
  val barcodesToAddOrIncrement: List<String> = emptyList(),
  val scanBatchId: UUID? = null,
)
