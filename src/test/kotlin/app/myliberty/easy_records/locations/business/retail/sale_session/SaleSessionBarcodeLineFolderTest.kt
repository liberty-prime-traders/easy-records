package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductIdentityDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.location_product.api.ScannedBarcodeResolver
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleStatus
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionKind
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionLine
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionTotals
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SessionIdentity
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedException
import app.myliberty.easy_records.util.business.Money
import app.myliberty.easy_records.util.enums.EsrPermission
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyCollection
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

class SaleSessionBarcodeLineFolderTest {

    private val productBarcodeDataFetcher = mock(ProductBarcodeDataFetcher::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val moduleGuard = mock(ModuleGuard::class.java)
    private val saleSessionBarcodeLineFolder = SaleSessionBarcodeLineFolder(
        ScannedBarcodeResolver(productBarcodeDataFetcher, locationProductDataFetcher),
        moduleGuard,
    )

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
        `when`(productBarcodeDataFetcher.findActiveOwningProductIds(anyCollection())).thenAnswer { invocation ->
            invocation.getArgument<Collection<String>>(0)
                .filter { barcodeValue -> barcodeValue == scannedBarcodeValue }
                .associateWith { scannedOrgProductId }
        }
        `when`(locationProductDataFetcher.findIdentitiesByOrgProductIds(listOf(scannedOrgProductId))).thenReturn(
            mapOf(scannedOrgProductId to LocationProductIdentityDto(scannedLocationProductId, scannedOrgProductId))
        )
        `when`(locationProductDataFetcher.findInactiveIds(setOf(scannedLocationProductId))).thenReturn(emptySet())
    }

    @Test
    fun `scans are refused by the module guard before any barcode is resolved`() {
        doThrow(ModuleNotGrantedException(listOf(Module.BARCODE_SCANNING)))
            .`when`(moduleGuard).requireGranted(Module.BARCODE_SCANNING)
        val lineRequestDto = SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(scannedBarcodeValue))

        assertThrows(ModuleNotGrantedException::class.java) {
            saleSessionBarcodeLineFolder.fold(emptySession, lineRequestDto)
        }
        verifyNoInteractions(productBarcodeDataFetcher, locationProductDataFetcher)
    }

    @Test
    fun `a request without a barcode is returned as it came, refusing nothing`() {
        val lineRequestDto = SaleSessionLineRequestDto(removals = listOf(scannedProductLine.identity))

        val foldedScans = saleSessionBarcodeLineFolder.fold(sessionWithScannedProduct, lineRequestDto)

        assertSame(lineRequestDto, foldedScans.lineRequestDto)
        assertEquals(emptyList<RefusedScan>(), foldedScans.refusedScans)
    }

    @Test
    fun `a product not on the sale is added as a new line of one, trimmed of spaces around the barcode`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            emptySession, SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf("  $scannedBarcodeValue "))
        ).lineRequestDto

        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("1"))), foldedRequest.additions)
        assertEquals(emptyList<String>(), foldedRequest.barcodesToAddOrIncrement)
    }

    @Test
    fun `a product already on the sale gets one more in the line's own unit, leaving its price alone`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct, SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(scannedBarcodeValue))
        ).lineRequestDto

        val expectedIncrement = SaleSessionLineUpdateDto(scannedProductLine.identity, quantityOf("3"), crateUnitId)
        assertEquals(listOf(expectedIncrement), foldedRequest.updates)
        assertEquals(emptyList<SaleSessionLineAddDto>(), foldedRequest.additions)
    }

    @Test
    fun `a product scanned twice in one request is added as one line of two, resolved once`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            emptySession,
            SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(scannedBarcodeValue, " $scannedBarcodeValue"))
        ).lineRequestDto

        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("2"))), foldedRequest.additions)
        verify(productBarcodeDataFetcher, times(1)).findActiveOwningProductIds(listOf(scannedBarcodeValue))
    }

    @Test
    fun `a product already on the sale scanned twice in one request gets two more`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct,
            SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(scannedBarcodeValue, scannedBarcodeValue))
        ).lineRequestDto

        val expectedIncrement = SaleSessionLineUpdateDto(scannedProductLine.identity, quantityOf("4"), crateUnitId)
        assertEquals(listOf(expectedIncrement), foldedRequest.updates)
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
                updates = listOf(otherLineEdit, pendingEdit), barcodesToAddOrIncrement = listOf(scannedBarcodeValue)
            )
        ).lineRequestDto

        val incrementedEdit = pendingEdit.copy(userProvidedQuantity = quantityOf("6"))
        assertEquals(listOf(otherLineEdit, incrementedEdit), foldedRequest.updates)
    }

    @Test
    fun `an addition of the product in the same request gets the extra one`() {
        val pendingAddition = SaleSessionLineAddDto(scannedLocationProductId, quantityOf("2"))

        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            emptySession,
            SaleSessionLineRequestDto(
                additions = listOf(pendingAddition), barcodesToAddOrIncrement = listOf(scannedBarcodeValue)
            )
        ).lineRequestDto

        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("3"))), foldedRequest.additions)
    }

    @Test
    fun `a line removed in the same request stays removed and the scan starts a fresh line`() {
        val foldedRequest = saleSessionBarcodeLineFolder.fold(
            sessionWithScannedProduct,
            SaleSessionLineRequestDto(
                removals = listOf(scannedProductLine.identity), barcodesToAddOrIncrement = listOf(scannedBarcodeValue)
            )
        ).lineRequestDto

        assertEquals(listOf(scannedProductLine.identity), foldedRequest.removals)
        assertEquals(listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("1"))), foldedRequest.additions)
        assertEquals(emptyList<SaleSessionLineUpdateDto>(), foldedRequest.updates)
    }

    @Test
    fun `a refused barcode among good ones is refused alone while the good ones still fold`() {
        val foldedScans = saleSessionBarcodeLineFolder.fold(
            emptySession,
            SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(scannedBarcodeValue, UNREGISTERED_BARCODE))
        )

        assertEquals(
            listOf(SaleSessionLineAddDto(scannedLocationProductId, quantityOf("1"))),
            foldedScans.lineRequestDto.additions
        )
        assertEquals(
            listOf(refusedScanOf(SaleFailureCode.Line.BARCODE_NOT_REGISTERED, UNREGISTERED_BARCODE, NOT_REGISTERED)),
            foldedScans.refusedScans
        )
    }

    @Test
    fun `a malformed barcode is refused with its format problem`() {
        `when`(productBarcodeDataFetcher.formatFailureOf("123")).thenReturn(BARCODE_FORMAT_FAILURE)

        val foldedScans = saleSessionBarcodeLineFolder.fold(emptySession, scanOf("123"))

        assertEquals(
            listOf(refusedScanOf(SaleFailureCode.Line.BARCODE_INVALID, "123", BARCODE_FORMAT_FAILURE)),
            foldedScans.refusedScans
        )
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `an unregistered barcode is offered for registration to a user who can register it`() {
        SessionContextProvider.getSession().permissions = setOf(EsrPermission.REGISTER_NEW_BARCODE)

        val foldedScans = saleSessionBarcodeLineFolder.fold(emptySession, scanOf(UNREGISTERED_BARCODE))

        assertEquals(
            listOf(
                refusedScanOf(
                    SaleFailureCode.Line.BARCODE_NOT_REGISTERED,
                    UNREGISTERED_BARCODE,
                    NOT_REGISTERED,
                    canRegisterBarcode = true
                )
            ),
            foldedScans.refusedScans
        )
    }

    @Test
    fun `an unregistered barcode scanned by a user who cannot register barcodes is not offered for registration`() {
        val foldedScans = saleSessionBarcodeLineFolder.fold(emptySession, scanOf(UNREGISTERED_BARCODE))

        assertEquals(
            listOf(refusedScanOf(SaleFailureCode.Line.BARCODE_NOT_REGISTERED, UNREGISTERED_BARCODE, NOT_REGISTERED)),
            foldedScans.refusedScans
        )
    }

    @Test
    fun `a barcode of a product this location does not stock is refused`() {
        `when`(locationProductDataFetcher.findIdentitiesByOrgProductIds(listOf(scannedOrgProductId)))
            .thenReturn(emptyMap())

        val foldedScans = saleSessionBarcodeLineFolder.fold(emptySession, scanOf(scannedBarcodeValue))

        assertEquals(
            listOf(
                refusedScanOf(
                    SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION,
                    scannedBarcodeValue,
                    "The product with barcode 4006381333931 is not sold at this location"
                )
            ),
            foldedScans.refusedScans
        )
        assertEquals(emptyList<SaleSessionLineAddDto>(), foldedScans.lineRequestDto.additions)
    }

    @Test
    fun `a barcode of a product inactive at this location is refused`() {
        `when`(locationProductDataFetcher.findInactiveIds(setOf(scannedLocationProductId)))
            .thenReturn(setOf(scannedLocationProductId))

        val foldedScans = saleSessionBarcodeLineFolder.fold(emptySession, scanOf(scannedBarcodeValue))

        assertEquals(
            listOf(SaleFailureCode.Line.BARCODE_PRODUCT_NOT_AT_LOCATION),
            foldedScans.refusedScans.map { refusedScan -> refusedScan.saleFailureCode }
        )
    }

    @Test
    fun `each refused barcode in a batch is refused once, in scan order`() {
        `when`(productBarcodeDataFetcher.formatFailureOf("123")).thenReturn(BARCODE_FORMAT_FAILURE)

        val foldedScans = saleSessionBarcodeLineFolder.fold(
            emptySession,
            SaleSessionLineRequestDto(
                barcodesToAddOrIncrement = listOf(
                    UNREGISTERED_BARCODE, scannedBarcodeValue, "123", " $UNREGISTERED_BARCODE "
                )
            )
        )

        assertEquals(
            listOf(
                refusedScanOf(SaleFailureCode.Line.BARCODE_NOT_REGISTERED, UNREGISTERED_BARCODE, NOT_REGISTERED),
                refusedScanOf(SaleFailureCode.Line.BARCODE_INVALID, "123", BARCODE_FORMAT_FAILURE),
            ),
            foldedScans.refusedScans
        )
    }

    private fun refusedScanOf(
        saleFailureCode: SaleFailureCode,
        barcodeValue: String,
        refusalMessage: String,
        canRegisterBarcode: Boolean = false,
    ) = RefusedScan(saleFailureCode, RefusedBarcodeDto(barcodeValue, refusalMessage, canRegisterBarcode))

    private fun scanOf(barcodeValue: String) =
        SaleSessionLineRequestDto(barcodesToAddOrIncrement = listOf(barcodeValue))

    private fun quantityOf(quantity: String) = PositiveUserProvidedQuantity.of(BigDecimal(quantity))

    companion object {
        private const val UNREGISTERED_BARCODE = "5901234123457"
        private const val NOT_REGISTERED = "Barcode 5901234123457 is not registered to any product"
        private const val BARCODE_FORMAT_FAILURE = "Barcode must be 8, 12, 13 or 14 digits"
    }
}
