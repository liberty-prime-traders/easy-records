package app.myliberty.easy_records.locations.business.retail.purchase_session.api.model

import java.time.OffsetDateTime
import java.util.UUID

data class PurchaseSessionHeader(
  val supplierId: UUID,
  val supplierName: String?,
  val notes: String?,
  val dateOrdered: OffsetDateTime?,
  val orderedById: UUID?,
  val orderedByName: String?,
)
