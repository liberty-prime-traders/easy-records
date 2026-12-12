package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import java.util.UUID

data class PurchaseSessionLineIdentity(
  val id: UUID? = null,
  val transientId: UUID? = null,
) {

  init {
    if ((id == null) == (transientId == null)) {
      throw LibertyGenericException("A purchase session line identity requires exactly one of id or transientId")
    }
  }

  fun key(): UUID = id ?: transientId!!

  fun isPersisted(): Boolean = id != null

  companion object {
    fun mintFresh(): PurchaseSessionLineIdentity = PurchaseSessionLineIdentity(transientId = UUID.randomUUID())

    fun persisted(id: UUID): PurchaseSessionLineIdentity = PurchaseSessionLineIdentity(id = id)
  }
}
