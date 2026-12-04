package app.myliberty.easy_records.cucumber.steps.locations.retail.opening_stock

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import java.math.BigDecimal

class OpeningStockSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext
) {

  @Given("opening stock of {string} is declared for {string} at a unit cost of {string}")
  fun declareOpeningStock(quantity: String, locationProductToken: String, unitCost: String) {
    val unitValueId = injectContext.get(OrganizationRetailKey.UNIT_VALUE)
    val openingStockLine = mapOf(
      "locationProductId" to injectContext.injectId(locationProductToken).toString(),
      "quantity" to BigDecimal(quantity),
      "quantityUnitId" to unitValueId.toString(),
      "unitCost" to BigDecimal(unitCost)
    )
    postDeclaration(openingStockLine)
  }

  // A blank cost unit leaves costUnitId out, so the cost is per the quantity's own unit.
  @Given("opening stock is declared:")
  fun declareOpeningStockFromTable(declarationTable: DataTable) {
    val declarationRow = declarationTable.asMaps().single()
    val openingStockLine = buildMap<String, Any> {
      put("locationProductId", injectContext.injectId(declarationRow.getValue("product")).toString())
      put("quantity", BigDecimal(declarationRow.getValue("quantity")))
      put("quantityUnitId", injectContext.injectId(declarationRow.getValue("unit")).toString())
      put("unitCost", BigDecimal(declarationRow.getValue("unit cost")))
      val costUnitToken = declarationRow["cost unit"]
      if (!costUnitToken.isNullOrBlank()) put("costUnitId", injectContext.injectId(costUnitToken).toString())
    }
    postDeclaration(openingStockLine)
  }

  // The declaration response is the only place the opening stock id and reference appear.
  private fun postDeclaration(openingStockLine: Map<String, Any>) {
    val declarationResponse = apiClient.post("/secured/opening-stock", listOf(openingStockLine))
    check(declarationResponse.statusCode == 200) {
      "Failed to declare opening stock: ${declarationResponse.asString()}"
    }
    val declarationJson = declarationResponse.jsonPath()
    injectContext.rememberText("openingStockId", declarationJson.getString("[0].id"))
    injectContext.rememberText("openingStockReference", declarationJson.getString("[0].referenceNumber"))
  }
}
