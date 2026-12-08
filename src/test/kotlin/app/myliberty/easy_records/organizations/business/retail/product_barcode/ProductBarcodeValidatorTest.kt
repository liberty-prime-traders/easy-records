package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductReference
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeConflict
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyCollection
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.UUID

class ProductBarcodeValidatorTest {

    private lateinit var productBarcodeRepository: ProductBarcodeRepository
    private lateinit var organizationProductDataFetcher: OrganizationProductDataFetcher
    private lateinit var productBarcodeValidator: ProductBarcodeValidator

    private val butter = OrganizationProductReference(UUID.randomUUID(), "Butter", "PRD000001")
    private val yogurt = OrganizationProductReference(UUID.randomUUID(), "Yogurt", "PRD000002")
    private val butterBarcodeValue = "4006381333931"
    private val yogurtBarcodeValue = "036000291452"
    private val freeBarcodeValue = "5901234123457"

    @BeforeEach
    fun setUp() {
        productBarcodeRepository = mock(ProductBarcodeRepository::class.java)
        organizationProductDataFetcher = mock(OrganizationProductDataFetcher::class.java)
        productBarcodeValidator = ProductBarcodeValidator(productBarcodeRepository, organizationProductDataFetcher)
    }

    @Test
    fun `every conflict is listed in the order the barcodes were entered`() {
        val barcodeValues = listOf(freeBarcodeValue, yogurtBarcodeValue, butterBarcodeValue)
        `when`(productBarcodeRepository.findActiveByBarcodeValueIn(barcodeValues)).thenReturn(
            listOf(
                ProductBarcodeEntity(butter.id, butterBarcodeValue, BarcodeType.EAN_13),
                ProductBarcodeEntity(yogurt.id, yogurtBarcodeValue, BarcodeType.UPC_A)
            )
        )
        `when`(organizationProductDataFetcher.findProductReferencesById(setOf(butter.id, yogurt.id)))
            .thenReturn(mapOf(butter.id to butter, yogurt.id to yogurt))

        val libertyGenericException = assertThrows(LibertyGenericException::class.java) {
            productBarcodeValidator.validateNewProductBarcodes(barcodeValues)
        }

        assertEquals("Already in use: 2 barcodes", libertyGenericException.message)
        assertEquals(
            listOf(
                BarcodeConflict(yogurtBarcodeValue, yogurt.id, "Yogurt", "PRD000002"),
                BarcodeConflict(butterBarcodeValue, butter.id, "Butter", "PRD000001")
            ),
            libertyGenericException.payload
        )
    }

    @Test
    fun `a single conflict gets the singular headline, and the conflict names its barcode and owner`() {
        `when`(organizationProductDataFetcher.isExistingProduct(yogurt.id)).thenReturn(true)
        val butterProductBarcodeEntity = ProductBarcodeEntity(butter.id, butterBarcodeValue, BarcodeType.EAN_13)
        `when`(organizationProductDataFetcher.findProductReferencesById(setOf(butter.id)))
            .thenReturn(mapOf(butter.id to butter))

        val libertyGenericException = assertThrows(LibertyGenericException::class.java) {
            productBarcodeValidator.validateAttach(yogurt.id, butterBarcodeValue, butterProductBarcodeEntity)
        }

        assertEquals("Already in use: 1 barcode", libertyGenericException.message)
        val butterConflict = BarcodeConflict(butterBarcodeValue, butter.id, "Butter", "PRD000001")
        assertEquals(listOf(butterConflict), libertyGenericException.payload)
        assertEquals("Barcode $butterBarcodeValue is already used by PRD000001 - Butter", butterConflict.message)
        verify(productBarcodeRepository, never()).findActiveByBarcodeValueIn(anyCollection())
    }

    @Test
    fun `barcodes no product holds pass without reading any product`() {
        `when`(productBarcodeRepository.findActiveByBarcodeValueIn(listOf(freeBarcodeValue))).thenReturn(emptyList())

        assertDoesNotThrow { productBarcodeValidator.validateNewProductBarcodes(listOf(freeBarcodeValue)) }
        verify(organizationProductDataFetcher, never()).findProductReferencesById(anyCollection())
    }

    @Test
    fun `the same barcode entered twice is refused before the database is read`() {
        val libertyGenericException = assertThrows(LibertyGenericException::class.java) {
            productBarcodeValidator.validateNewProductBarcodes(listOf(freeBarcodeValue, freeBarcodeValue))
        }

        assertEquals("The same barcode was entered more than once", libertyGenericException.message)
        assertNull(libertyGenericException.payload)
        verify(productBarcodeRepository, never()).findActiveByBarcodeValueIn(anyCollection())
    }

    @Test
    fun `a malformed barcode is refused before the database is read`() {
        val libertyGenericException = assertThrows(LibertyGenericException::class.java) {
            productBarcodeValidator.validateNewProductBarcodes(listOf(freeBarcodeValue, "4006381333932"))
        }

        assertEquals("Barcode check digit is invalid", libertyGenericException.message)
        verify(productBarcodeRepository, never()).findActiveByBarcodeValueIn(anyCollection())
    }

    @Test
    fun `attaching to a product that does not exist is refused before the barcode is checked`() {
        `when`(organizationProductDataFetcher.isExistingProduct(yogurt.id)).thenReturn(false)

        assertThrows(UpdatingNonExistingRecordException::class.java) {
            productBarcodeValidator.validateAttach(yogurt.id, "not a barcode", null)
        }
        verify(productBarcodeRepository, never()).findActiveByBarcodeValueIn(anyCollection())
    }
}
