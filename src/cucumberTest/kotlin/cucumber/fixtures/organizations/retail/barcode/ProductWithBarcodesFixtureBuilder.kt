package app.myliberty.easy_records.cucumber.fixtures.organizations.retail.barcode

import app.myliberty.easy_records.cucumber.fixtures.FixtureBuilder
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductWithBarcodesInsertDto
import io.restassured.response.Response
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ProductWithBarcodesFixtureBuilder(
  injectContext: InjectContext,
  apiClient: ApiClient,
) : FixtureBuilder<OrganizationProductWithBarcodesInsertDto>(injectContext, apiClient) {

  override val endpoint = "/secured/products/with-barcodes"

  override fun defaultDto() = OrganizationProductWithBarcodesInsertDto(
    productName = "Test Product",
    productGroupId = injectContext.get(OrganizationRetailKey.PRODUCT_GROUP),
    baseUnitId = injectContext.get(OrganizationRetailKey.UNIT_VALUE),
    barcodeValues = listOf(DEFAULT_BARCODE_VALUE),
  )

  fun createNamedWithBarcodes(productName: String, barcodeValues: List<String>): Response =
    createForResponse(defaultDto().copy(productName = productName, barcodeValues = barcodeValues))

  fun expireBarcode(productBarcodeId: UUID) {
    val response = apiClient.put("/secured/product-barcodes/$productBarcodeId/expire")
    check(response.statusCode == 200) { "Failed to expire barcode $productBarcodeId: ${response.asString()}" }
  }

  companion object {
    private const val DEFAULT_BARCODE_VALUE = "4006381333931"
  }
}
