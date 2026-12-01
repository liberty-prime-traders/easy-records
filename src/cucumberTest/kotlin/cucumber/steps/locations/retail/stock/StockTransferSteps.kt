package app.myliberty.easy_records.cucumber.steps.locations.retail.stock

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import io.restassured.response.Response

class StockTransferSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext
) {

  private val objectMapper = jacksonObjectMapper()

  @Given("the current location is remembered as {string}")
  fun rememberCurrentLocation(keyName: String) {
    injectContext.rememberText(keyName, injectContext.get(PersistentKey.LOCATION).toString())
  }

  @When("requests and database checks run at the location {string}")
  fun runRequestsAndChecksAtLocation(locationToken: String) {
    injectContext.persist(PersistentKey.LOCATION, injectContext.injectId(locationToken))
  }

  @When("I add {string} to the draft transfer {string} as line {string} with quantity {int}")
  fun addDraftLine(locationProductIdToken: String, transferToken: String, lineName: String, quantity: Int) {
    val orderReferenceNumber = injectContext.inject(transferToken)
    val locationProductId = injectContext.injectId(locationProductIdToken)
    val referencesBefore = draftLineReferences(apiClient.get("/secured/stock-transfers/$orderReferenceNumber"))
    val addResponse = apiClient.post(
      "/secured/stock-transfers/$orderReferenceNumber/lines",
      mapOf("additions" to listOf(mapOf("locationProductId" to locationProductId, "quantityDispatched" to quantity)))
    )
    check(addResponse.statusCode == 200) { "Failed to add line $lineName: ${addResponse.asString()}" }
    val added = draftLineReferences(addResponse) - referencesBefore
    check(added.size == 1) { "Adding line $lineName should create exactly one draft line, found ${added.size}" }
    injectContext.storeNamedText(LocationRetailKey.STOCK_TRANSFER_LINE_REFERENCE, lineName, added.single())
  }

  private fun draftLineReferences(response: Response): Set<String> =
    objectMapper.readTree(response.asString()).path("dispatch").path("lines")
      .map { it.path("dispatchLineReferenceNumber").asText() }.toSet()

  @Given("the transfer {string} is received at the location {string}")
  fun receiveTransferAtDestination(orderReferenceToken: String, destinationLocationToken: String) {
    val orderReferenceNumber = injectContext.inject(orderReferenceToken)
    val destinationLocationId = injectContext.injectId(destinationLocationToken)
    val ownLocationId = injectContext.find(PersistentKey.LOCATION)
    injectContext.persist(PersistentKey.LOCATION, destinationLocationId)
    try {
      val transferResponse = apiClient.get("/secured/stock-transfers/$orderReferenceNumber")
      check(transferResponse.statusCode == 200) {
        "Failed to read transfer $orderReferenceNumber: ${transferResponse.asString()}"
      }
      val dispatchLineReferenceNumbers = objectMapper.readTree(transferResponse.asString())
        .path("dispatch").path("lines").map { it.path("dispatchLineReferenceNumber").asText() }.distinct()
      check(dispatchLineReferenceNumbers.isNotEmpty()) { "Transfer $orderReferenceNumber has no dispatched lines" }
      var receiptReferenceNumber = ""
      dispatchLineReferenceNumbers.forEach { dispatchLineReferenceNumber ->
        val confirmResponse = apiClient.post(
          "/secured/stock-transfers/$orderReferenceNumber/lines/confirm/$dispatchLineReferenceNumber"
        )
        check(confirmResponse.statusCode == 200) {
          "Failed to confirm $dispatchLineReferenceNumber: ${confirmResponse.asString()}"
        }
        receiptReferenceNumber = objectMapper.readTree(confirmResponse.asString())
          .path("receipt").path("referenceNumber").asText()
      }
      val completeResponse = apiClient.post("/secured/stock-transfers/$receiptReferenceNumber/complete")
      check(completeResponse.statusCode == 200) {
        "Failed to complete receipt $receiptReferenceNumber: ${completeResponse.asString()}"
      }
    } finally {
      ownLocationId?.let { injectContext.persist(PersistentKey.LOCATION, it) }
    }
  }
}
