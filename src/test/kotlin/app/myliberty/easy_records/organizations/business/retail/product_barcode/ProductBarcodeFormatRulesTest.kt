package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ProductBarcodeFormatRulesTest {

    @Test
    fun `an empty barcode is required`() {
        assertEquals("Barcode is required", ProductBarcodeFormatRules.formatFailure(""))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["400638133393A", "4006 381333931", "-400638133393", "４００６３８１３３３９３１"]
    )
    fun `a barcode with anything but ASCII digits is refused`(barcodeValue: String) {
        assertEquals("Barcode must contain digits only", ProductBarcodeFormatRules.formatFailure(barcodeValue))
    }

    @ParameterizedTest
    @ValueSource(strings = ["1234567", "123456789", "12345678901", "123456789012345"])
    fun `a barcode of a length no type has is refused with every allowed length`(barcodeValue: String) {
        assertEquals(
            "Barcode must be 8, 12, 13 or 14 digits long",
            ProductBarcodeFormatRules.formatFailure(barcodeValue)
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["96385075", "036000291453", "4006381333932", "10012345678903"])
    fun `a barcode whose last digit is not its GS1 check digit is refused`(barcodeValue: String) {
        assertEquals("Barcode check digit is invalid", ProductBarcodeFormatRules.formatFailure(barcodeValue))
    }

    @ParameterizedTest
    @ValueSource(strings = ["96385074", "036000291452", "4006381333931", "10012345678902", "00000000"])
    fun `a barcode with a valid GS1 check digit passes`(barcodeValue: String) {
        assertNull(ProductBarcodeFormatRules.formatFailure(barcodeValue))
    }

    @ParameterizedTest
    @CsvSource("96385074,EAN_8", "036000291452,UPC_A", "4006381333931,EAN_13", "10012345678902,GTIN_14")
    fun `the barcode type is named by the digit count`(barcodeValue: String, expectedBarcodeType: BarcodeType) {
        assertEquals(expectedBarcodeType, BarcodeType.requiredForBarcodeValue(barcodeValue))
    }

    @Test
    fun `a digit count no type has is refused when a type is required`() {
        val libertyGenericException = assertThrows(LibertyGenericException::class.java) {
            BarcodeType.requiredForBarcodeValue("123456789")
        }
        assertEquals("No barcode type has 9 digits", libertyGenericException.message)
    }
}
