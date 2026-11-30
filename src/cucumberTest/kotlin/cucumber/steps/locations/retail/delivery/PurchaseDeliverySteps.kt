package app.myliberty.easy_records.cucumber.steps.locations.retail.delivery

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.PurchaseRequests
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import java.math.BigDecimal
import java.util.UUID

class PurchaseDeliverySteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val purchaseRequests: PurchaseRequests
) {

  private val objectMapper = jacksonObjectMapper()

  @Given("a delivery is recorded on the purchase with lines:")
  fun recordDelivery(deliveryLinesTable: DataTable) {
    recordDeliveryAt("{{now}}", deliveryLinesTable)
  }

  @Given("a delivery dated {string} is recorded on the purchase with lines:")
  fun recordDeliveryAt(deliveredAt: String, deliveryLinesTable: DataTable) {
    val deliveryRows = deliveryLinesTable.asMaps()
    val deliveryLines = deliveryRows.map { row ->
      purchaseRequests.deliveryLine(
        purchaseLineId = injectContext.injectId(row.getValue("product")),
        quantity = BigDecimal(row.getValue("quantity")),
        unitId = purchaseRequests.unitIdOf(row),
        unitCost = BigDecimal(row.getValue("unit cost"))
      )
    }
    val deliveryRequest = purchaseRequests.deliveryRequest(
      injectContext.get(LocationRetailKey.PURCHASE), deliveredAt, deliveryLines
    )
    val response = apiClient.post("/secured/deliveries", deliveryRequest)
    check(response.statusCode == 200) { "Failed to record delivery: ${response.asString()}" }
    val deliveryReferences = response.jsonPath().getList<String>("deliveries.referenceNumber")
    injectContext.storeText(LocationRetailKey.DELIVERY_REFERENCE, deliveryReferences.last())
    injectContext.storeText(LocationRetailKey.DELIVERY, response.jsonPath().getList<String>("deliveries.id").last())
    rememberNamedLines(deliveryRows, response.asString())
  }

  // The optional "line" column names a row: {{deliveryLineId:NAME}} and {{deliveryLineReference:NAME}}.
  // Rows are matched to response lines by purchase line, so a product twice in one delivery cannot be named.
  private fun rememberNamedLines(deliveryRows: List<Map<String, String>>, responseBody: String) {
    val recordedLineNodes = objectMapper.readTree(responseBody).path("deliveries").last().path("lines").toList()
    val recordedLineByPurchaseLineId = recordedLineNodes.associateBy { lineNode ->
      lineNode.path("purchaseLineId").asText()
    }
    check(recordedLineByPurchaseLineId.size == recordedLineNodes.size) {
      "A delivery line cannot be named when two lines share a purchase line"
    }
    deliveryRows.filter { deliveryRow -> deliveryRow["line"].isNullOrBlank().not() }.forEach { deliveryRow ->
      val purchaseLineId = injectContext.injectId(deliveryRow.getValue("product"))
      val recordedLineNode = recordedLineByPurchaseLineId.getValue(purchaseLineId.toString())
      val lineName = deliveryRow.getValue("line")
      val lineId = UUID.fromString(recordedLineNode.path("id").asText())
      injectContext.storeNamed(LocationRetailKey.DELIVERY_LINE, lineName, lineId)
      val lineReference = recordedLineNode.path("referenceNumber").asText()
      injectContext.storeNamedText(LocationRetailKey.DELIVERY_LINE_REFERENCE, lineName, lineReference)
    }
  }
}
