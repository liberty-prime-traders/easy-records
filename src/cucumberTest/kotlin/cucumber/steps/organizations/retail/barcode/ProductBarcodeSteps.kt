package app.myliberty.easy_records.cucumber.steps.organizations.retail.barcode

import app.myliberty.easy_records.cucumber.fixtures.organizations.retail.barcode.ProductWithBarcodesFixtureBuilder
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import io.cucumber.java.en.Given
import java.util.UUID

class ProductBarcodeSteps(
  private val injectContext: InjectContext,
  private val productWithBarcodesFixtureBuilder: ProductWithBarcodesFixtureBuilder,
) {

  @Given("a product named {string} with the barcode {string} exists")
  fun createNamedProductWithBarcode(productName: String, barcodeValue: String) {
    createNamedProductWithBarcodes(productName, barcodeValue)
  }

  @Given("a product named {string} with the barcodes {string} exists")
  fun createNamedProductWithBarcodes(productName: String, commaSeparatedBarcodeValues: String) {
    val barcodeValues = commaSeparatedBarcodeValues.split(",").map { barcodeValue -> barcodeValue.trim() }
    val response = productWithBarcodesFixtureBuilder.createNamedWithBarcodes(productName, barcodeValues)
    val orgProductId = ResponseContext.idFromResponse(response)
    val referenceNumber = checkNotNull(response.jsonPath().getString("referenceNumber")) {
      "Product response has no referenceNumber: ${response.asString()}"
    }
    injectContext.store(OrganizationRetailKey.PRODUCT, orgProductId)
    injectContext.storeNamed(OrganizationRetailKey.PRODUCT, productName, orgProductId)
    injectContext.storeNamedText(OrganizationRetailKey.PRODUCT_REFERENCE, productName, referenceNumber)
    barcodeValues.forEach { barcodeValue ->
      val productBarcodeIdPath = "persistedBarcodes.find { it.barcodeValue == '$barcodeValue' }.id"
      val productBarcodeId = checkNotNull(response.jsonPath().getString(productBarcodeIdPath)) {
        "Product response has no persisted barcode $barcodeValue: ${response.asString()}"
      }
      injectContext.storeNamed(OrganizationRetailKey.PRODUCT_BARCODE, barcodeValue, UUID.fromString(productBarcodeId))
    }
  }

  @Given("the barcode {string} has been expired")
  fun expireBarcode(productBarcodeToken: String) {
    productWithBarcodesFixtureBuilder.expireBarcode(injectContext.injectId(productBarcodeToken))
  }
}
