package app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto

import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import com.fasterxml.jackson.annotation.JsonProperty
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class PurchaseSessionResponseDto(
  val sessionId: UUID,
  val locationId: UUID,
  val purchaseId: UUID?,
  val referenceNumber: String?,
  val purchaseStatus: PurchaseStatus,
  val supplierId: UUID,
  val supplierName: String?,
  val notes: String?,
  val dateOrdered: OffsetDateTime?,
  val orderedById: UUID?,
  val orderedByName: String?,
  val createdById: UUID,
  val createdByName: String,
  val createdAt: OffsetDateTime,
  val lastUpdatedAt: OffsetDateTime,
  val lastAccessedById: UUID,
  val lastAccessedByName: String,
  val lastAccessedAt: OffsetDateTime,
  val orderedTotal: BigDecimal,
  val lineCount: Int,
  val lines: List<PurchaseSessionLineResponseDto>,
  val uiOptions: PurchaseSessionUiOptions,
  val refusedBarcodes: List<RefusedBarcodeDto> = emptyList(),
)

data class PurchaseSessionUiOptions(
  val canAddLines: Boolean,
  val canEditLines: Boolean,
  val canChangeSupplier: Boolean,
  val canSaveDraft: Boolean,
  val canPlaceOrder: Boolean,
  val canCopyPurchase: Boolean,
  val saveDraftBlockers: List<String>,
  val placeOrderBlockers: List<String>,
  val showActiveUserWarning: Boolean,
)

data class PurchaseSessionLineResponseDto(
  val id: UUID?,
  val transientId: UUID?,
  val referenceNumber: String?,
  val locationProductId: UUID,
  val productLabel: String,
  val productPrintLabel: String,
  val baseUnitId: UUID,
  @get:JsonProperty("quantityOrdered")
  val userProvidedQuantityOrdered: BigDecimal,
  val unitId: UUID,
  val storageUnitsPerUserProvidedUnit: Long,
  val unitCost: BigDecimal,
  val lineTotal: BigDecimal,
  val productActive: Boolean,
)

data class PurchaseSessionSummaryDto(
  val sessionId: UUID,
  val purchaseId: UUID?,
  val referenceNumber: String?,
  val supplierId: UUID,
  val supplierName: String?,
  val lineCount: Int,
  val orderedTotal: BigDecimal,
  val createdById: UUID,
  val createdByName: String,
  val createdAt: OffsetDateTime,
  val lastUpdatedAt: OffsetDateTime,
  val lastAccessedById: UUID,
  val lastAccessedByName: String,
  val lastAccessedAt: OffsetDateTime,
)
