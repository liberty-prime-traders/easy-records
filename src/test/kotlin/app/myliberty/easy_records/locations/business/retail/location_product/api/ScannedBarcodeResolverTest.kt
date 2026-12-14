package app.myliberty.easy_records.locations.business.retail.location_product.api

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.ProductBarcodeDataFetcher
import app.myliberty.easy_records.util.enums.EsrPermission
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyCollection
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

class ScannedBarcodeResolverTest {

    private val productBarcodeDataFetcher = mock(ProductBarcodeDataFetcher::class.java)
    private val locationProductDataFetcher = mock(LocationProductDataFetcher::class.java)
    private val scannedBarcodeResolver = ScannedBarcodeResolver(productBarcodeDataFetcher, locationProductDataFetcher)

    private val milkBarcodeValue = "4006381333931"
    private val teaBarcodeValue = "036000291452"
    private val coffeeBarcodeValue = "96385074"
    private val unregisteredBarcodeValue = "5901234123457"
    private val milkOrgProductId = UUID.randomUUID()
    private val teaOrgProductId = UUID.randomUUID()
    private val coffeeOrgProductId = UUID.randomUUID()
    private val milkLocationProductId = UUID.randomUUID()
    private val teaLocationProductId = UUID.randomUUID()

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `a batch resolves with one query per step, each barcode to its own answer`() {
        SessionContextProvider.getSession().permissions = setOf(EsrPermission.REGISTER_NEW_BARCODE)
        val scannedBarcodeValues =
            listOf(milkBarcodeValue, teaBarcodeValue, coffeeBarcodeValue, unregisteredBarcodeValue, milkBarcodeValue)
        val wellFormedBarcodeValues = scannedBarcodeValues.distinct()
        `when`(productBarcodeDataFetcher.formatFailureOf(anyString())).thenReturn(null)
        `when`(productBarcodeDataFetcher.findActiveOwningProductIds(wellFormedBarcodeValues)).thenReturn(
            mapOf(
                milkBarcodeValue to milkOrgProductId,
                teaBarcodeValue to teaOrgProductId,
                coffeeBarcodeValue to coffeeOrgProductId,
            )
        )
        `when`(
            locationProductDataFetcher.findIdentitiesByOrgProductIds(
                listOf(milkOrgProductId, teaOrgProductId, coffeeOrgProductId)
            )
        ).thenReturn(
            mapOf(
                milkOrgProductId to LocationProductIdentityDto(milkLocationProductId, milkOrgProductId),
                teaOrgProductId to LocationProductIdentityDto(teaLocationProductId, teaOrgProductId),
            )
        )
        `when`(locationProductDataFetcher.findInactiveIds(setOf(milkLocationProductId, teaLocationProductId)))
            .thenReturn(setOf(teaLocationProductId))

        val resolutionsByBarcodeValue = scannedBarcodeResolver.resolveAll(scannedBarcodeValues)

        assertEquals(
            mapOf(
                milkBarcodeValue to ScannedBarcodeResolution.Found(milkLocationProductId),
                teaBarcodeValue to ScannedBarcodeResolution.NotActiveAtLocation,
                coffeeBarcodeValue to ScannedBarcodeResolution.NotActiveAtLocation,
                unregisteredBarcodeValue to ScannedBarcodeResolution.NotRegistered(canRegisterBarcode = true),
            ),
            resolutionsByBarcodeValue
        )
        verify(productBarcodeDataFetcher, times(1)).findActiveOwningProductIds(wellFormedBarcodeValues)
    }

    @Test
    fun `a batch of malformed barcodes looks up neither owners nor location products`() {
        `when`(productBarcodeDataFetcher.formatFailureOf(anyString())).thenReturn("Barcode check digit is invalid")

        val resolutionsByBarcodeValue = scannedBarcodeResolver.resolveAll(listOf("4006381333932", "123"))

        assertEquals(
            mapOf(
                "4006381333932" to ScannedBarcodeResolution.InvalidFormat("Barcode check digit is invalid"),
                "123" to ScannedBarcodeResolution.InvalidFormat("Barcode check digit is invalid"),
            ),
            resolutionsByBarcodeValue
        )
        verify(productBarcodeDataFetcher, never()).findActiveOwningProductIds(anyCollection())
        verify(locationProductDataFetcher, never()).findIdentitiesByOrgProductIds(anyCollection())
    }

    @Test
    fun `more distinct barcodes than one resolution takes are refused as a whole, while repeats count once`() {
        `when`(productBarcodeDataFetcher.formatFailureOf(anyString())).thenReturn("Barcode check digit is invalid")
        val atTheLimit = (1..ScannedBarcodeResolver.MAX_BARCODES_PER_RESOLUTION).map { index -> "barcode-$index" }

        assertEquals(atTheLimit.size, scannedBarcodeResolver.resolveAll(atTheLimit + atTheLimit.first()).size)
        val tooManyBarcodesException = assertThrows(LibertyGenericException::class.java) {
            scannedBarcodeResolver.resolveAll(atTheLimit + "barcode-over-the-limit")
        }
        assertEquals("At most 100 different barcodes can be scanned in one request", tooManyBarcodesException.message)
    }
}
