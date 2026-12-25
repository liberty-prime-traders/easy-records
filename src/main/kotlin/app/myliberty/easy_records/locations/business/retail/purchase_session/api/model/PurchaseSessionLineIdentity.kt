package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailure
import app.myliberty.easy_records.locations.business.retail.purchase_activity.api.PurchaseFailureCode
import java.util.UUID

data class PurchaseSessionLineIdentity(
  val id: UUID? = null,
  val transientId: UUID? = null,
) {

  init {
    val exactlyOneIdProvided = (id == null) != (transientId == null)
    if (!exactlyOneIdProvided) {
      throw PurchaseFailure(
        PurchaseFailureCode.Request.IDENTITY_INVALID,
        "A product line could not be understood. Refresh the page and try again."
      )
    }
  }

  fun key(): UUID = id ?: transientId
    ?: throw IllegalStateException("A purchase line identity needs a saved or temporary line id")

  fun isPersisted(): Boolean = id != null

  companion object {
    fun mintFreshIdentity(): PurchaseSessionLineIdentity = PurchaseSessionLineIdentity(transientId = UUID.randomUUID())
    fun persisted(id: UUID): PurchaseSessionLineIdentity = PurchaseSessionLineIdentity(id = id)
  }
}
