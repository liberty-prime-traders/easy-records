package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductBarcodeScanner
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductForPurchaseDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.PurchaseBarcodeScansDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedProductForPurchaseDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseSessionLineIdentity
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedException
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.business.MoneyDisplay
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class PurchaseSessionBarcodeLineFolderTest {

  private val locationProductBarcodeScanner = mock(LocationProductBarcodeScanner::class.java)
  private val moduleGuard = mock(ModuleGuard::class.java)
  private val folder = PurchaseSessionBarcodeLineFolder(locationProductBarcodeScanner, moduleGuard)

  private val barcodeValue = "4006381333931"
  private val milkProductId = UUID.randomUUID()
  private val milkBaseUnitId = UUID.randomUUID()
  private val crateUnitId = UUID.randomUUID()
  private val milkProduct = LocationProductForPurchaseDto(
    id = milkProductId,
    orgProductId = UUID.randomUUID(),
    referenceNumber = "P-1",
    productName = "Milk",
    productGroupName = "Drinks",
    baseUnitId = milkBaseUnitId,
    lastPurchasePrice = MoneyDisplay.of(BigDecimal("7.50")),
  )
  private val scannedMilk = PurchaseBarcodeScansDto(
    foundProducts = listOf(ScannedProductForPurchaseDto(barcodeValue, milkProduct)),
    refusedBarcodes = emptyList(),
  )
  private val milkLine = purchaseSessionLine(
    identity = PurchaseSessionLineIdentity.persisted(UUID.randomUUID()),
    locationProductId = milkProductId,
    baseUnitId = milkBaseUnitId,
    quantityOrdered = "2",
    unitId = crateUnitId,
    storageUnitsPerUserProvidedUnit = 12,
    unitCost = "10.00",
  )
  private val emptySession = purchaseSession()
  private val sessionWithMilk = purchaseSession(lines = listOf(milkLine))

  @BeforeEach
  fun setUp() {
    `when`(locationProductBarcodeScanner.findForPurchase(anyList())).thenReturn(scannedMilk)
  }

  @Test
  fun `scans are refused by the module guard before any barcode is resolved`() {
    doThrow(ModuleNotGrantedException(listOf(Module.BARCODE_SCANNING)))
      .`when`(moduleGuard).requireGranted(Module.BARCODE_SCANNING)

    assertThrows(ModuleNotGrantedException::class.java) {
      folder.fold(emptySession, requestWithBarcodes(barcodeValue))
    }
    verifyNoInteractions(locationProductBarcodeScanner)
  }

  @Test
  fun `a request without a barcode is returned as it came, refusing nothing`() {
    val request = PurchaseSessionLineRequestDto(removals = listOf(milkLine.identity))

    val foldedScans = folder.fold(sessionWithMilk, request)

    assertSame(request, foldedScans.purchaseSessionLineRequestDto)
    assertEquals(emptyList<RefusedBarcodeDto>(), foldedScans.refusedBarcodes)
    verifyNoInteractions(moduleGuard, locationProductBarcodeScanner)
  }

  @Test
  fun `a product not on the purchase is added as a new line of one in its base unit at its last cost`() {
    val foldedRequest = folder.fold(emptySession, requestWithBarcodes("  $barcodeValue ")).purchaseSessionLineRequestDto

    assertEquals(
      listOf(
        PurchaseSessionLineAddDto(
          locationProductId = milkProductId,
          userProvidedQuantityOrdered = quantityOf("1"),
          unitId = milkBaseUnitId,
          unitCost = Money.of(BigDecimal("7.50")),
        )
      ),
      foldedRequest.additions,
    )
    assertEquals(emptyList<String>(), foldedRequest.barcodesToAddOrIncrement)
  }

  @Test
  fun `a product already on the purchase gets one more in the line's own unit and cost`() {
    val foldedRequest = folder.fold(sessionWithMilk, requestWithBarcodes(barcodeValue)).purchaseSessionLineRequestDto

    assertEquals(
      listOf(
        PurchaseSessionLineUpdateDto(
          identity = milkLine.identity,
          userProvidedQuantityOrdered = quantityOf("3"),
          unitId = crateUnitId,
          unitCost = Money.of(BigDecimal("10.00")),
        )
      ),
      foldedRequest.updates,
    )
    assertEquals(emptyList<PurchaseSessionLineAddDto>(), foldedRequest.additions)
  }

  @Test
  fun `an edit pending on the product's line gets the extra one, keeping its new unit and cost`() {
    val pieceUnitId = UUID.randomUUID()
    val pendingEdit = PurchaseSessionLineUpdateDto(
      milkLine.identity, quantityOf("5"), pieceUnitId, Money.of(BigDecimal("9.50"))
    )
    val otherEdit = PurchaseSessionLineUpdateDto(
      PurchaseSessionLineIdentity.mintFreshIdentity(),
      quantityOf("1"),
      pieceUnitId,
      Money.of(BigDecimal("1.00")),
    )

    val foldedRequest = folder.fold(
      sessionWithMilk,
      PurchaseSessionLineRequestDto(
        updates = listOf(otherEdit, pendingEdit),
        barcodesToAddOrIncrement = listOf(barcodeValue),
      ),
    ).purchaseSessionLineRequestDto

    val expectedUpdates = listOf(otherEdit, pendingEdit.copy(userProvidedQuantityOrdered = quantityOf("6")))
    assertEquals(expectedUpdates, foldedRequest.updates)
  }

  @Test
  fun `an addition of the product in the same request gets the extra one`() {
    val pendingAddition = PurchaseSessionLineAddDto(
      locationProductId = milkProductId,
      userProvidedQuantityOrdered = quantityOf("2"),
      unitId = crateUnitId,
      unitCost = Money.of(BigDecimal("9.50")),
    )

    val foldedRequest = folder.fold(
      emptySession,
      PurchaseSessionLineRequestDto(
        additions = listOf(pendingAddition),
        barcodesToAddOrIncrement = listOf(barcodeValue),
      ),
    ).purchaseSessionLineRequestDto

    assertEquals(
      listOf(pendingAddition.copy(userProvidedQuantityOrdered = quantityOf("3"))),
      foldedRequest.additions,
    )
  }

  @Test
  fun `a line removed in the same request stays removed and the scan starts a fresh line`() {
    val foldedRequest = folder.fold(
      sessionWithMilk,
      PurchaseSessionLineRequestDto(
        removals = listOf(milkLine.identity),
        barcodesToAddOrIncrement = listOf(barcodeValue),
      ),
    ).purchaseSessionLineRequestDto

    assertEquals(listOf(milkLine.identity), foldedRequest.removals)
    assertEquals(
      listOf(
        PurchaseSessionLineAddDto(
          locationProductId = milkProductId,
          userProvidedQuantityOrdered = quantityOf("1"),
          unitId = milkBaseUnitId,
          unitCost = Money.of(BigDecimal("7.50")),
        )
      ),
      foldedRequest.additions,
    )
    assertEquals(emptyList<PurchaseSessionLineUpdateDto>(), foldedRequest.updates)
  }

  @Test
  fun `a refused barcode among good ones is refused alone while the good ones still fold`() {
    val refused = RefusedBarcodeDto("5901234123457", "Not registered", false)
    `when`(locationProductBarcodeScanner.findForPurchase(anyList()))
      .thenReturn(scannedMilk.copy(refusedBarcodes = listOf(refused)))

    val foldedScans = folder.fold(emptySession, requestWithBarcodes(barcodeValue, "5901234123457"))

    assertEquals(1, foldedScans.purchaseSessionLineRequestDto.additions.size)
    assertEquals(listOf(refused), foldedScans.refusedBarcodes)
  }

  @Test
  fun `a product scanned twice in one request is added as one line of two and resolved once`() {
    val foldedRequest = folder.fold(
      emptySession,
      requestWithBarcodes(barcodeValue, " $barcodeValue"),
    ).purchaseSessionLineRequestDto

    assertEquals(1, foldedRequest.additions.size)
    assertEquals(quantityOf("2"), foldedRequest.additions.single().userProvidedQuantityOrdered)
    verify(locationProductBarcodeScanner).findForPurchase(listOf(barcodeValue, barcodeValue))
  }

  @Test
  fun `a product already on the purchase scanned twice gets two more`() {
    val foldedRequest = folder.fold(
      sessionWithMilk,
      requestWithBarcodes(barcodeValue, barcodeValue),
    ).purchaseSessionLineRequestDto

    assertEquals(quantityOf("4"), foldedRequest.updates.single().userProvidedQuantityOrdered)
  }

  private fun requestWithBarcodes(vararg barcodes: String) =
    PurchaseSessionLineRequestDto(barcodesToAddOrIncrement = barcodes.toList())

  private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
