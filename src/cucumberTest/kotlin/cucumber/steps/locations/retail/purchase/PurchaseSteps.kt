package app.myliberty.easy_records.cucumber.steps.locations.retail.purchase

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.PurchaseRequests
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.restassured.response.Response
import java.math.BigDecimal

class PurchaseSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val purchaseRequests: PurchaseRequests
) {

  @Given("a draft purchase from {string} with lines:")
  fun createDraft(supplierId: String, linesTable: DataTable) =
    createPurchase("/secured/purchases/draft", supplierId, linesTable)

  @Given("an order from {string} with lines:")
  fun createOrder(supplierId: String, linesTable: DataTable) =
    createPurchase("/secured/purchases/order", supplierId, linesTable)

  @Given("the following quantities are canceled on the purchase:")
  fun cancelLines(cancelTable: DataTable) {
    val purchaseId = injectContext.get(LocationRetailKey.PURCHASE)
    val cancelRequests = cancelTable.asMaps().map { row ->
      mapOf(
        "purchaseLineId" to injectContext.inject(row.getValue("product")),
        "quantityCanceled" to BigDecimal(row.getValue("quantity"))
      )
    }
    val response = apiClient.put("/secured/purchases/$purchaseId/line-cancel-quantities", cancelRequests)
    check(response.statusCode == 200) { "Failed to cancel purchase lines: ${response.asString()}" }
  }

  private fun createPurchase(path: String, supplierId: String, linesTable: DataTable) {
    val orderLines = linesTable.asMaps().map { row ->
      purchaseRequests.orderLine(
        locationProductId = injectContext.injectId(row.getValue("product")),
        quantity = BigDecimal(row.getValue("quantity")),
        unitId = purchaseRequests.unitIdOf(row),
        unitCost = BigDecimal(row.getValue("unit cost"))
      )
    }
    val purchaseRequest = purchaseRequests.orderRequest(
      injectContext.injectId(supplierId), orderLines
    )
    val response = apiClient.post(path, purchaseRequest)
    check(response.statusCode == 200) { "Failed to create purchase at $path: ${response.asString()}" }
    rememberPurchase(response)
  }

  private fun rememberPurchase(response: Response) {
    injectContext.store(LocationRetailKey.PURCHASE, ResponseContext.idFromResponse(response))
    injectContext.storeText(LocationRetailKey.PURCHASE_REFERENCE, response.jsonPath().getString("referenceNumber"))
    val lineProductNames = response.jsonPath().getList<String>("lines.locationProduct.productName")
    lineProductNames.forEachIndexed { lineIndex, productName ->
      val lineJson = "lines[$lineIndex]"
      injectContext.storeNamedText(
        LocationRetailKey.PURCHASE_LINE, productName, response.jsonPath().getString("$lineJson.id")
      )
      injectContext.storeNamedText(
        LocationRetailKey.PURCHASE_LINE_REFERENCE, productName, response.jsonPath().getString("$lineJson.referenceNumber")
      )
    }
  }
}
