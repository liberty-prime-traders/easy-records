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
  val lineRequestDto: PurchaseSessionLineRequestDto,
  val refusedBarcodes: List<RefusedBarcodeDto>,
)

@Component
class PurchaseSessionBarcodeLineFolder(
  private val locationProductBarcodeScanner: LocationProductBarcodeScanner,
  private val moduleGuard: ModuleGuard,
) {

  fun fold(session: PurchaseSession, lineRequestDto: PurchaseSessionLineRequestDto): FoldedPurchaseScans {
    if (lineRequestDto.barcodesToAddOrIncrement.isEmpty()) {
      return FoldedPurchaseScans(lineRequestDto, emptyList())
    }
    moduleGuard.requireGranted(Module.BARCODE_SCANNING)
    val scannedBarcodeValues = lineRequestDto.barcodesToAddOrIncrement.map { StringUtils.normalize(it) }
    val scans = locationProductBarcodeScanner.findForPurchase(scannedBarcodeValues)
    val productsByBarcodeValue = scans.foundProducts.associateBy { it.barcodeValue }
    val requestWithoutBarcodes = lineRequestDto.copy(barcodesToAddOrIncrement = emptyList())
    val foldedRequest = scannedBarcodeValues.fold(requestWithoutBarcodes) { requestSoFar, barcodeValue ->
      productsByBarcodeValue[barcodeValue]
        ?.let { scannedProduct -> foldScan(session, requestSoFar, scannedProduct.productForPurchase) }
        ?: requestSoFar
    }
    return FoldedPurchaseScans(foldedRequest, scans.refusedBarcodes)
  }

  private fun foldScan(
    session: PurchaseSession,
    lineRequestDto: PurchaseSessionLineRequestDto,
    product: LocationProductForPurchaseDto,
  ): PurchaseSessionLineRequestDto {
    val removedLineKeys = lineRequestDto.removals.map { it.key() }.toSet()
    val existingLine = session.lines.firstOrNull { line ->
      line.locationProductId == product.id && line.identity.key() !in removedLineKeys
    }
    if (existingLine != null) {
      val pendingUpdate = lineRequestDto.updates.firstOrNull { update ->
        update.identity.key() == existingLine.identity.key()
      }
      if (pendingUpdate != null) {
        val incrementedUpdate = pendingUpdate.copy(
          userProvidedQuantityOrdered = plusOne(pendingUpdate.userProvidedQuantityOrdered)
        )
        return lineRequestDto.copy(
          updates = lineRequestDto.updates.map { update ->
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
      return lineRequestDto.copy(updates = lineRequestDto.updates + lineIncrement)
    }

    val pendingAddition = lineRequestDto.additions.firstOrNull { addition ->
      addition.locationProductId == product.id
    }
    if (pendingAddition != null) {
      val incrementedAddition = pendingAddition.copy(
        userProvidedQuantityOrdered = plusOne(pendingAddition.userProvidedQuantityOrdered)
      )
      return lineRequestDto.copy(
        additions = lineRequestDto.additions.map { addition ->
          if (addition === pendingAddition) incrementedAddition else addition
        }
      )
    }
    val newLine = PurchaseSessionLineAddDto(
      locationProductId = product.id,
      userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
      unitId = product.baseUnitId,
      unitCost = Money.of(product.lastPurchasePrice.toBigDecimal()),
    )
    return lineRequestDto.copy(additions = lineRequestDto.additions + newLine)
  }

  private fun plusOne(positiveUserProvidedQuantity: PositiveUserProvidedQuantity): PositiveUserProvidedQuantity =
    PositiveUserProvidedQuantity.of(positiveUserProvidedQuantity.toBigDecimal() + BigDecimal.ONE)

  private fun plusOne(quantity: BigDecimal): PositiveUserProvidedQuantity =
    PositiveUserProvidedQuantity.of(quantity + BigDecimal.ONE)
}
