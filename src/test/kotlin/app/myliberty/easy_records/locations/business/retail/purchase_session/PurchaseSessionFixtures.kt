package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductSummaryDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftLineSnapshotDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseLineResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseResponseDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionHeader
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLine
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.util.enums.PaymentStatus
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

internal val testSupplierId: UUID = UUID.fromString("11111111-1111-1111-1111-111111111111")
internal val testLocationId: UUID = UUID.fromString("22222222-2222-2222-2222-222222222222")
internal val testUserId: UUID = UUID.fromString("33333333-3333-3333-3333-333333333333")

internal fun purchaseSession(
  sessionId: UUID = UUID.randomUUID(),
  locationId: UUID = testLocationId,
  purchaseId: UUID? = null,
  referenceNumber: String? = null,
  status: PurchaseStatus = PurchaseStatus.DRAFT,
  header: PurchaseSessionHeader = purchaseSessionHeader(),
  lines: List<PurchaseSessionLine> = emptyList(),
  removedLineIds: Set<UUID> = emptySet(),
  lastProcessedScanBatchId: UUID? = null,
  purchaseSignature: PurchaseDraftSignature? = null,
  sessionRef: Long? = 1L,
): PurchaseSession {
  val now = OffsetDateTime.parse("2026-12-12T09:00:00Z")
  return PurchaseSession(
    sessionId = sessionId,
    locationId = locationId,
    purchaseId = purchaseId,
    referenceNumber = referenceNumber,
    originalPurchaseStatus = status,
    createdById = testUserId,
    createdAt = now,
    lastUpdatedAt = now,
    lastAccessedById = testUserId,
    lastAccessedAt = now,
    header = header,
    lines = lines,
    removedLineIds = removedLineIds,
    lastProcessedScanBatchId = lastProcessedScanBatchId,
    purchaseSignature = purchaseSignature,
    sessionRef = sessionRef,
  )
}

internal fun purchaseSessionHeader(
  supplierId: UUID = testSupplierId,
  supplierName: String? = "Acme Supplies",
  notes: String? = "Call before delivery",
  dateOrdered: OffsetDateTime? = null,
  orderedById: UUID? = null,
  orderedByName: String? = null,
) = PurchaseSessionHeader(
  supplierId = supplierId,
  supplierName = supplierName,
  notes = notes,
  dateOrdered = dateOrdered,
  orderedById = orderedById,
  orderedByName = orderedByName,
)

internal fun purchaseSessionLine(
  identity: PurchaseSessionLineIdentity = PurchaseSessionLineIdentity.mintFreshIdentity(),
  referenceNumber: String? = null,
  locationProductId: UUID = UUID.randomUUID(),
  productLabel: String = "P-1 - Drinks - Milk",
  productPrintLabel: String = "P-1 - Milk",
  baseUnitId: UUID = UUID.randomUUID(),
  quantityOrdered: String = "2",
  unitId: UUID = baseUnitId,
  storageUnitsPerUserProvidedUnit: Long = 1,
  unitCost: String = "10.00",
) = PurchaseSessionLine(
  identity = identity,
  referenceNumber = referenceNumber,
  locationProductId = locationProductId,
  productLabel = productLabel,
  productPrintLabel = productPrintLabel,
  baseUnitId = baseUnitId,
  userProvidedQuantityOrdered = BigDecimal(quantityOrdered),
  unitId = unitId,
  storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
  unitCost = BigDecimal(unitCost),
)

internal fun purchaseLineResponse(
  id: UUID = UUID.randomUUID(),
  referenceNumber: String = "POL-1",
  locationProduct: LocationProductSummaryDto = LocationProductSummaryDto(
    id = UUID.randomUUID(),
    referenceNumber = "P-1",
    orgProductId = UUID.randomUUID(),
    productName = "Milk",
    productGroupName = "Drinks",
    baseUnitId = UUID.randomUUID(),
  ),
  quantityOrdered: String = "2",
  unitId: UUID = locationProduct.baseUnitId,
  storageUnitsPerUserProvidedUnit: Long = 1,
  unitCost: String = "10.00",
  lineTotal: String = "20.00",
) = PurchaseLineResponseDto(
  id = id,
  referenceNumber = referenceNumber,
  locationProduct = locationProduct,
  userProvidedQuantityOrdered = BigDecimal(quantityOrdered),
  unitId = unitId,
  storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
  conversionFactor = BigDecimal.ONE,
  unitCost = BigDecimal(unitCost),
  lineTotal = BigDecimal(lineTotal),
  quantityDelivered = BigDecimal.ZERO,
  quantityPendingDelivery = BigDecimal(quantityOrdered),
  quantityCanceled = BigDecimal.ZERO,
  quantityNetOrdered = BigDecimal(quantityOrdered),
  storageQuantityDelivered = BigDecimal.ZERO,
  storagePendingDeliveryQty = BigDecimal(quantityOrdered),
  storageQuantityCanceled = BigDecimal.ZERO,
  storageNetOrderedQty = BigDecimal(quantityOrdered),
  quantityDeliveredBreakdown = "",
  quantityPendingDeliveryBreakdown = "",
  quantityCanceledBreakdown = "",
  quantityNetOrderedBreakdown = "",
)

internal fun purchaseDraftSnapshot(
  purchaseId: UUID = UUID.randomUUID(),
  supplierId: UUID = testSupplierId,
  notes: String? = "Call before delivery",
  dateOrdered: OffsetDateTime? = null,
  orderedById: UUID? = null,
  status: PurchaseStatus = PurchaseStatus.DRAFT,
  lines: List<PurchaseDraftLineSnapshotDto> = emptyList(),
) = PurchaseDraftSnapshotDto(
  id = purchaseId,
  referenceNumber = "PO-1",
  supplierId = supplierId,
  supplierName = "Acme Supplies",
  purchaseStatus = status,
  notes = notes,
  dateOrdered = dateOrdered,
  orderedById = orderedById,
  orderedByName = null,
  lines = lines,
)

internal fun purchaseDraftLineSnapshot(
  id: UUID = UUID.randomUUID(),
  locationProductId: UUID = UUID.randomUUID(),
  quantityOrdered: String = "2",
  unitId: UUID = UUID.randomUUID(),
  storageUnitsPerUserProvidedUnit: Long = 1,
  unitCost: String = "10.00",
) = PurchaseDraftLineSnapshotDto(
  id = id,
  referenceNumber = "POL-1",
  locationProductId = locationProductId,
  productLabel = "P-1 - Drinks - Milk",
  productPrintLabel = "P-1 - Milk",
  baseUnitId = unitId,
  userProvidedQuantityOrdered = BigDecimal(quantityOrdered),
  unitId = unitId,
  storageUnitsPerUserProvidedUnit = storageUnitsPerUserProvidedUnit,
  unitCost = BigDecimal(unitCost),
  lineTotal = BigDecimal(quantityOrdered).multiply(BigDecimal(unitCost)),
)

internal fun purchaseResponse(
  id: UUID = UUID.randomUUID(),
  referenceNumber: String = "PO-1",
  supplierId: UUID = testSupplierId,
  supplierName: String? = "Acme Supplies",
  status: PurchaseStatus = PurchaseStatus.DRAFT,
  notes: String? = "Call before delivery",
  dateOrdered: OffsetDateTime? = null,
  orderedById: UUID? = null,
  orderedBy: String? = null,
  lines: List<PurchaseLineResponseDto> = emptyList(),
) = PurchaseResponseDto(
  id = id,
  referenceNumber = referenceNumber,
  supplierId = supplierId,
  supplierName = supplierName,
  purchaseStatus = status,
  paymentStatus = PaymentStatus.UNPAID,
  notes = notes,
  dateOrdered = dateOrdered,
  orderedBy = orderedBy,
  orderedById = orderedById,
  createdBy = "Test User",
  createdOn = OffsetDateTime.parse("2026-12-12T09:00:00Z"),
  lines = lines,
  orderedTotal = lines.fold(BigDecimal.ZERO) { total, line -> total.add(line.lineTotal) },
  deliveredTotal = BigDecimal.ZERO,
  paymentCeiling = BigDecimal.ZERO,
  deliveries = emptyList(),
)
