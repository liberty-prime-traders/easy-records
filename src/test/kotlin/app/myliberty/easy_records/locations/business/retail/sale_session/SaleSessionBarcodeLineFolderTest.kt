package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductIdentityDto
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionKind
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SaleSessionTotals
import app.myliberty.easy_records.locations.business.retail.sale_session.api.SessionIdentity
import app.myliberty.easy_records.locations.business.retail.sale_session.api.UnregisteredBarcode
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.enums.EsrPermission
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class SaleSessionBarcodeLineFolderTest {

    private val productBarcodeDataFetcher = mock(ProductBarcodeDataFetcher::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val saleSessionBarcodeLineFolder =
        SaleSessionBarcodeLineFolder(productBarcodeDataFetcher, locationProductDataFetcher)

    private val scannedBarcodeValue = "4006381333931"
    private val scannedOrgProductId = UUID.randomUUID()
    private val scannedLocationProductId = UUID.randomUUID()
    private val crateUnitId = UUID.randomUUID()

    private val scannedProductLine = SaleSessionLine(
        identity = SessionIdentity.mintFreshIdentity(),
        locationProductId = scannedLocationProductId,
        productLabel = "Milk",
        productPrintLabel = "Milk",
        userProvidedQuantity = BigDecimal("2"),
        unitId = crateUnitId,
        baseUnitId = UUID.randomUUID(),
        storageUnitsPerUserProvidedUnit = 12L,
        lineTotal = BigDecimal("240.00"),
        defaultSalePrice = BigDecimal("10.00"),
    )

    private val emptySession = SaleSession(
        sessionId = UUID.randomUUID(),
        locationId = UUID.randomUUID(),
        saleId = null,
        saleVersion = null,
        productsVersion = 0L,
        productsReservedAtVersion = 0L,
        originalStatus = SaleStatus.DRAFT,
        createdById = UUID.randomUUID(),
        createdAt = OffsetDateTime.now(),
        lastUpdatedAt = OffsetDateTime.now(),
        lastAccessedById = UUID.randomUUID(),
        lastAccessedAt = OffsetDateTime.now(),
        header = SaleSessionHeader(
            referenceNumber = null, contactId = UUID.randomUUID(), soldById = null, dateSold = null, notes = null
        ),
        saleLines = emptyList(),
        saleAdjustments = emptyList(),
        salePayments = emptyList(),
        totals = SaleSessionTotals.ZERO,
        kind = SaleSessionKind.SALE,
    )

    private val sessionWithScannedProduct = emptySession.copy(saleLines = listOf(scannedProductLine))

    @BeforeEach
    fun setUp() {
        `when`(productBarcodeDataFetcher.formatFailureOf(anyString())).thenReturn(null)
        `when`(productBarcodeDataFetcher.findActiveOwningProductId(scannedBarcodeValue)).thenReturn(scannedOrgProductId)
        `when`(locationProductDataFetcher.findIdentitiesByOrgProductIds(listOf(scannedOrgProductId))).thenReturn(
            mapOf(scannedOrgProductId to LocationProductIdentityDto(scannedLocationProductId, scannedOrgProductId))
        )
        `when`(locationProductDataFetcher.findInactiveIds(setOf(scannedLocationProductId))).thenReturn(emptySet())
    }

    @Test
    fun `a request without a barcode is returned as it came`() {
        val lineRequestDto = SaleSessionLineRequestDto(removals = listOf(scannedProductLine.identity))

        assertSame(lineRequestDto, saleSessionBarcodeLineFolder.fold(sessionWithScannedProduct, lineRequestDto))
    }

    @Test
    fun `a product not on the sale is added as a new line of one, trimmed of spaces around the barcode`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            emptySession, SaleSessionLineRequestDto(barcodeToAddOrIncrement = "  $scannedBarcodeValue ")
        )

        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("1"))), foldedRequest.additions)
        assertNull(foldedRequest.barcodeToAddOrIncrement)
    }

    @Test
    fun `a product already on the sale gets one more in the line's own unit, leaving its price alone`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct, SaleSessionLineRequestDto(barcodeToAddOrIncrement = scannedBarcodeValue)
        )

        val expectedIncrement = SaleSessionLineUpdateDto(scannedProductLine.identity, quantityOf("3"), crateUnitId)
        assertEquals(listOf(expectedIncrement), foldedRequest.updates)
        assertEquals(emptyList<SaleSessionLineAddDto>(), foldedRequest.additions)
    }

    @Test
    fun `an edit pending on the product's line gets the extra one, keeping its new unit and price`() {
        val pieceUnitId = UUID.randomUUID()
        val pendingEdit = SaleSessionLineUpdateDto(
            scannedProductLine.identity, quantityOf("5"), pieceUnitId, Money.of(BigDecimal("9.50"))
        )
        val otherLineEdit = SaleSessionLineUpdateDto(SessionIdentity.mintFreshIdentity(), quantityOf("1"), pieceUnitId)

        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct,
            SaleSessionLineRequestDto(
                updates = listOf(otherLineEdit, pendingEdit), barcodeToAddOrIncrement = scannedBarcodeValue
            )
        )

        val incrementedEdit = pendingEdit.copy(userProvidedQuantity = quantityOf("6"))
        assertEquals(listOf(otherLineEdit, incrementedEdit), foldedRequest.updates)
    }

    @Test
    fun `an addition of the product in the same request gets the extra one`() {
        val pendingAddition = SaleSessionLineAddDto(scannedLocationProductId, quantityOf("2"))

        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            emptySession,
            SaleSessionLineRequestDto(
                additions = listOf(pendingAddition), barcodeToAddOrIncrement = scannedBarcodeValue
            )
        )

        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("3"))), foldedRequest.additions)
    }

    @Test
    fun `a line removed in the same request stays removed and the scan starts a fresh line`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct,
            SaleSessionLineRequestDto(
                removals = listOf(scannedProductLine.identity), barcodeToAddOrIncrement = scannedBarcodeValue
            )
        )

        assertEquals(listOf(scannedProductLine.identity), foldedRequest.removals)
        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("1"))), foldedRequest.additions)
        assertEquals(emptyList<SaleSessionLineUpdateDto>(), foldedRequest.updates)
    }

    @Test
    fun `a malformed barcode is refused with its format problem`() {
        `when`(productBarcodeDataFetcher.formatFailureOf("123")).thenReturn("Barcode must be 8, 12, 13 or 14 digits")

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionBarcodeLineFolder.fold(emptySession, SaleSessionLineRequestDto(barcodeToAddOrIncrement = "123"))
        }

        assertEquals(SaleFailureCode.Line.BARCODE_INVALID, saleFailure.code)
        assertEquals("Barcode must be 8, 12, 13 or 14 digits", saleFailure.message)
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `an unregistered barcode is refused with the barcode in the body, offered to a user who can register it`() {
        val unregisteredBarcodeValue = "5901234123457"
        SessionContextProvider.getSession().permissions = setOf(EsrPermission.REGISTER_NEW_BARCODE)

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionBarcodeLineFolder.fold(
                emptySession, SaleSessionLineRequestDto(barcodeToAddOrIncrement = unregisteredBarcodeValue)
            )
        }

        assertEquals(SaleFailureCode.Line.BARCODE_NOT_REGISTERED, saleFailure.code)
        assertEquals("Barcode 5901234123457 is not registered to any product", saleFailure.message)
        assertEquals(UnregisteredBarcode(unregisteredBarcodeValue, canRegisterBarcode = true), saleFailure.payload)
    }

    @Test
    fun `an unregistered barcode scanned by a user who cannot register barcodes says so in the body`() {
        val unregisteredBarcodeValue = "5901234123457"

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionBarcodeLineFolder.fold(
                emptySession, SaleSessionLineRequestDto(barcodeToAddOrIncrement = unregisteredBarcodeValue)
            )
        }

        assertEquals(UnregisteredBarcode(unregisteredBarcodeValue, canRegisterBarcode = false), saleFailure.payload)
    }

    @Test
    fun `a barcode of a product this location does not stock is refused`() {
        `when`(locationProductDataFetcher.findIdentitiesByOrgProductIds(listOf(scannedOrgProductId)))
            .thenReturn(emptyMap())

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionBarcodeLineFolder.fold(emptySession, scanOf(scannedBarcodeValue))
        }

        assertEquals(SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION, saleFailure.code)
        assertEquals("The product with barcode 4006381333931 is not sold at this location", saleFailure.message)
    }

    @Test
    fun `a barcode of a product inactive at this location is refused`() {
        `when`(locationProductDataFetcher.findInactiveIds(setOf(scannedLocationProductId)))
            .thenReturn(setOf(scannedLocationProductId))

        val saleFailure = assertThrows(SaleFailure::class.java) {
            saleSessionBarcodeLineFolder.fold(emptySession, scanOf(scannedBarcodeValue))
        }

        assertEquals(SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION, saleFailure.code)
    }

    private fun scanOf(barcodeValue: String) = SaleSessionLineRequestDto(barcodeToAddOrIncrement = barcodeValue)

    private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))
}
