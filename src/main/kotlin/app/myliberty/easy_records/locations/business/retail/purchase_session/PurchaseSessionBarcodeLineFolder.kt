package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductBarcodeScanner
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductForPurchaseDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSession
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.springframework.stereotype.Component
import java.math.BigDecimal

data class FoldedPurchaseScans(
  val purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
  val refusedBarcodes: List<RefusedBarcodeDto>,
)

@Component
class PurchaseSessionBarcodeLineFolder(
  private val locationProductBarcodeScanner: LocationProductBarcodeScanner,
  private val moduleGuard: ModuleGuard,
) {

  fun fold(
    session: PurchaseSession,
    purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
  ): FoldedPurchaseScans {
    if (purchaseSessionLineRequestDto.barcodesToAddOrIncrement.isEmpty()) {
      return FoldedPurchaseScans(purchaseSessionLineRequestDto, emptyList())
    }
    moduleGuard.requireGranted(Module.BARCODE_SCANNING)
    val scannedBarcodeValues = purchaseSessionLineRequestDto.barcodesToAddOrIncrement
      .map { barcodeValue -> StringUtils.normalize(barcodeValue) }
    val productBarcodeScans = locationProductBarcodeScanner.findForPurchase(scannedBarcodeValues)
    val productsByBarcodeValue = productBarcodeScans.foundProducts
      .associateBy { product -> product.barcodeValue }
    val requestWithoutBarcodes = purchaseSessionLineRequestDto.copy(barcodesToAddOrIncrement = emptyList())
    val foldedRequest = scannedBarcodeValues.fold(requestWithoutBarcodes) { requestSoFar, barcodeValue ->
      val scannedProduct = productsByBarcodeValue[barcodeValue]
      if (scannedProduct == null) {
        requestSoFar
      } else {
        foldScan(session, requestSoFar, scannedProduct.productForPurchase)
      }
    }
    return FoldedPurchaseScans(foldedRequest, productBarcodeScans.refusedBarcodes)
  }

  private fun foldScan(
    session: PurchaseSession,
    purchaseSessionLineRequestDto: PurchaseSessionLineRequestDto,
    locationProductForPurchase: LocationProductForPurchaseDto,
  ): PurchaseSessionLineRequestDto {
    val removedLineKeys = purchaseSessionLineRequestDto.removals.map { it.key() }.toSet()
    val existingLine = session.lines.firstOrNull { line ->
      val isSameProduct = line.locationProductId == locationProductForPurchase.id
      val remainsInSession = line.identity.key() !in removedLineKeys
      isSameProduct && remainsInSession
    }
    if (existingLine != null) {
      val pendingUpdate = purchaseSessionLineRequestDto.updates.firstOrNull { update ->
        update.identity.key() == existingLine.identity.key()
      }
      if (pendingUpdate != null) {
        val incrementedUpdate = pendingUpdate.copy(
          userProvidedQuantityOrdered = plusOne(pendingUpdate.userProvidedQuantityOrdered)
        )
        return purchaseSessionLineRequestDto.copy(
          updates = purchaseSessionLineRequestDto.updates.map { update ->
            if (update === pendingUpdate) incrementedUpdate else update
          }
        )
      }
      val lineIncrement = PurchaseSessionLineUpdateDto(
        identity = existingLine.identity,
        userProvidedQuantityOrdered = plusOne(existingLine.userProvidedQuantityOrdered),
        unitId = existingLine.unitId,
        unitCost = Money.of(existingLine.unitCost),
      )
      return purchaseSessionLineRequestDto.copy(updates = purchaseSessionLineRequestDto.updates + lineIncrement)
    }

    val pendingAddition = purchaseSessionLineRequestDto.additions.firstOrNull { addition ->
      addition.locationProductId == locationProductForPurchase.id
    }
    if (pendingAddition != null) {
      val incrementedAddition = pendingAddition.copy(
        userProvidedQuantityOrdered = plusOne(pendingAddition.userProvidedQuantityOrdered)
      )
      return purchaseSessionLineRequestDto.copy(
        additions = purchaseSessionLineRequestDto.additions.map { addition ->
          if (addition === pendingAddition) incrementedAddition else addition
        }
      )
    }
    val newLine = PurchaseSessionLineAddDto(
      locationProductId = locationProductForPurchase.id,
      userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
      unitId = locationProductForPurchase.baseUnitId,
      unitCost = Money.of(locationProductForPurchase.lastPurchasePrice.toBigDecimal()),
    )
    return purchaseSessionLineRequestDto.copy(additions = purchaseSessionLineRequestDto.additions + newLine)
  }

  private fun plusOne(positiveUserProvidedQuantity: PositiveUserProvidedQuantity): PositiveUserProvidedQuantity =
    PositiveUserProvidedQuantity.of(positiveUserProvidedQuantity.toBigDecimal() + BigDecimal.ONE)

  private fun plusOne(quantity: BigDecimal): PositiveUserProvidedQuantity =
    PositiveUserProvidedQuantity.of(quantity + BigDecimal.ONE)
}
