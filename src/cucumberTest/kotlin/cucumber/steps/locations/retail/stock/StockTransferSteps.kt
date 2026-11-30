package app.myliberty.easy_records.cucumber.steps.locations.retail.stock

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.java.en.Given

class StockTransferSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext
) {

  private val objectMapper = jacksonObjectMapper()

  // The destination confirms every dispatched line and completes the receipt, as its own location.
  @Given("the transfer {string} is received at the location {string}")
  fun receiveTransferAtDestination(orderReferenceToken: String, destinationLocationToken: String) {
    val orderReferenceNumber = injectContext.inject(orderReferenceToken)
    val destinationLocationId = injectContext.injectId(destinationLocationToken)
    val ownLocationId = injectContext.find(PersistentKey.LOCATION)
    injectContext.persist(PersistentKey.LOCATION, destinationLocationId)
    try {
      val transferResponse = apiClient.get("/secured/stock-transfers/$orderReferenceNumber")
      check(transferResponse.statusCode == 200) { "Failed to read transfer $orderReferenceNumber: ${transferResponse.asString()}" }
      val dispatchLineReferenceNumbers = objectMapper.readTree(transferResponse.asString())
        .path("dispatch").path("lines").map { it.path("dispatchLineReferenceNumber").asText() }.distinct()
      check(dispatchLineReferenceNumbers.isNotEmpty()) { "Transfer $orderReferenceNumber has no dispatched lines" }
      var receiptReferenceNumber = ""
      dispatchLineReferenceNumbers.forEach { dispatchLineReferenceNumber ->
        val confirmResponse = apiClient.post(
          "/secured/stock-transfers/$orderReferenceNumber/lines/confirm/$dispatchLineReferenceNumber"
        )
        check(confirmResponse.statusCode == 200) { "Failed to confirm $dispatchLineReferenceNumber: ${confirmResponse.asString()}" }
        receiptReferenceNumber = objectMapper.readTree(confirmResponse.asString()).path("receipt").path("referenceNumber").asText()
      }
      val completeResponse = apiClient.post("/secured/stock-transfers/$receiptReferenceNumber/complete")
      check(completeResponse.statusCode == 200) { "Failed to complete receipt $receiptReferenceNumber: ${completeResponse.asString()}" }
    } finally {
      ownLocationId?.let { injectContext.persist(PersistentKey.LOCATION, it) }
    }
  }
}
