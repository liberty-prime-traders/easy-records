package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.util.business.DateTimes
import java.util.UUID

class PurchaseSessionBuilder(private val sessionId: UUID) {

  private val now = DateTimes.Offset.Now.organization()
  private val userId = SessionContextProvider.getUserId()
  private val locationId = SessionContextProvider.getLocationId()

  private var purchaseId: UUID? = null
  private var referenceNumber: String? = null
  private var originalPurchaseStatus = PurchaseStatus.DRAFT
  private var header: PurchaseSessionHeader? = null
  private var lines: List<PurchaseSessionLine> = emptyList()

  fun linkedToPurchase(
    purchaseId: UUID,
    referenceNumber: String,
    originalPurchaseStatus: PurchaseStatus,
  ): PurchaseSessionBuilder = apply {
    this.purchaseId = purchaseId
    this.referenceNumber = referenceNumber
    this.originalPurchaseStatus = originalPurchaseStatus
  }

  fun withHeader(header: PurchaseSessionHeader): PurchaseSessionBuilder = apply {
    this.header = header
  }

  fun withLines(lines: List<PurchaseSessionLine>): PurchaseSessionBuilder = apply {
    this.lines = lines
  }

  fun build(): PurchaseSession = PurchaseSession(
    sessionId = sessionId,
    locationId = locationId,
    purchaseId = purchaseId,
    referenceNumber = referenceNumber,
    originalPurchaseStatus = originalPurchaseStatus,
    createdById = userId,
    createdAt = now,
    lastUpdatedAt = now,
    lastAccessedById = userId,
    lastAccessedAt = now,
    header = header ?: throw IllegalStateException("A purchase session needs a header before it is built"),
    lines = lines,
  )
}
