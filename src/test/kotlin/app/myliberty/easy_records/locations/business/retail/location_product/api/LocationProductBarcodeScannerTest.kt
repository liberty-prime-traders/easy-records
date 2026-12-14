package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductDto
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductEntity
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductMapper
import app.myliberty.easy_records.locations.business.retail.location_product.LocationProductRepository
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import app.myliberty.easy_records.util.business.MoneyDisplay
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class LocationProductBarcodeScannerTest {

    private val scannedBarcodeResolver = mock(ScannedBarcodeResolver::class.java)
    private val locationProductRepository = mock(LocationProductRepository::class.java)
    private val locationProductMapper = mock(LocationProductMapper::class.java)
    private val locationProductBarcodeScanner =
        LocationProductBarcodeScanner(scannedBarcodeResolver, locationProductRepository, locationProductMapper)

    private val milkBarcodeValue = "4006381333931"
    private val unregisteredBarcodeValue = "5901234123457"
    private val inactiveBarcodeValue = "036000291452"

    @Test
    fun `found barcodes return their products in one load, trimmed, repeated and its last price rounded to money`() {
        val locationProductEntity = mock(LocationProductEntity::class.java)
        val milkLocationProductDto = milkLocationProductDto(lastPurchasePrice = BigDecimal("0.8333"))
        `when`(scannedBarcodeResolver.resolveAll(listOf(milkBarcodeValue)))
            .thenReturn(mapOf(milkBarcodeValue to ScannedBarcodeResolution.Found(milkLocationProductDto.id)))
        `when`(locationProductRepository.findAllById(listOf(milkLocationProductDto.id)))
            .thenReturn(listOf(locationProductEntity))
        `when`(locationProductMapper.toDomainDto(locationProductEntity)).thenReturn(milkLocationProductDto)

        val purchaseBarcodeScansDto =
            locationProductBarcodeScanner.findForPurchase(listOf(" $milkBarcodeValue ", milkBarcodeValue))

        val expectedProductForPurchase = LocationProductForPurchaseDto(
            id = milkLocationProductDto.id,
            orgProductId = milkLocationProductDto.orgProductId,
            referenceNumber = "LP0001",
            productName = "Milk",
            productGroupName = "Dairy",
            baseUnitId = milkLocationProductDto.baseUnitId,
            lastPurchasePrice = MoneyDisplay.of(BigDecimal("0.83")),
        )
        assertEquals(
            PurchaseBarcodeScansDto(
                foundProducts = listOf(ScannedProductForPurchaseDto(milkBarcodeValue, expectedProductForPurchase)),
                refusedBarcodes = emptyList(),
            ),
            purchaseBarcodeScansDto
        )
    }

    @Test
    fun `refused barcodes are answered beside each other without loading any product`() {
        `when`(scannedBarcodeResolver.resolveAll(listOf("123", unregisteredBarcodeValue, inactiveBarcodeValue)))
            .thenReturn(
                mapOf(
                    "123" to ScannedBarcodeResolution.InvalidFormat("Barcode must be 8, 12, 13 or 14 digits"),
                    unregisteredBarcodeValue to ScannedBarcodeResolution.NotRegistered(canRegisterBarcode = true),
                    inactiveBarcodeValue to ScannedBarcodeResolution.NotActiveAtLocation,
                )
            )

        val purchaseBarcodeScansDto = locationProductBarcodeScanner.findForPurchase(
            listOf("123", unregisteredBarcodeValue, inactiveBarcodeValue)
        )

        assertEquals(
            listOf(
                RefusedBarcodeDto("123", "Barcode must be 8, 12, 13 or 14 digits", canRegisterBarcode = false),
                RefusedBarcodeDto(
                    unregisteredBarcodeValue,
                    "Barcode 5901234123457 is not registered to any product",
                    canRegisterBarcode = true,
                ),
                RefusedBarcodeDto(
                    inactiveBarcodeValue,
                    "The product with barcode 036000291452 is not active at this location",
                    canRegisterBarcode = false,
                ),
            ),
            purchaseBarcodeScansDto.refusedBarcodes
        )
        assertEquals(emptyList<ScannedProductForPurchaseDto>(), purchaseBarcodeScansDto.foundProducts)
        verifyNoInteractions(locationProductRepository)
    }

    private fun milkLocationProductDto(lastPurchasePrice: BigDecimal?) = LocationProductDto(
        id = UUID.randomUUID(),
        createdById = UUID.randomUUID(),
        createdOn = OffsetDateTime.now(),
        referenceNumber = "LP0001",
        orgProductId = UUID.randomUUID(),
        productName = "Milk",
        productGroupName = "Dairy",
        categoryId = UUID.randomUUID(),
        baseUnitId = UUID.randomUUID(),
        lastPurchasePrice = lastPurchasePrice,
        status = ProductStatus.ACTIVE,
    )
}
