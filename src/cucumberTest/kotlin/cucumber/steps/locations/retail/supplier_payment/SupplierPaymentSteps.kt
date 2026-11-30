package app.myliberty.easy_records.cucumber.steps.locations.retail.supplier_payment

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import io.restassured.response.Response
import java.math.BigDecimal

class SupplierPaymentSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val responseContext: ResponseContext
) {

  @Given("a payment of {string} is made on the purchase with {string}")
  fun recordPayment(amount: String, paymentMethodId: String) {
    val response = apiClient.post(
      "/secured/supplier-payments",
      mapOf(
        "purchaseId" to injectContext.get(LocationRetailKey.PURCHASE).toString(),
        "paymentMethodId" to injectContext.inject(paymentMethodId),
        "amount" to BigDecimal(amount),
        "paymentDate" to injectContext.inject("{{now}}")
      )
    )
    check(response.statusCode == 200) { "Failed to record supplier payment: ${response.asString()}" }
    rememberPayment(response)
  }

  @When("the supplier payment in the response is remembered")
  fun rememberPaymentFromResponse() {
    val response = checkNotNull(responseContext.lastResponse) { "No response to remember a payment from" }
    check(response.statusCode == 200) { "The payment was not recorded: ${response.asString()}" }
    rememberPayment(response)
  }

  private fun rememberPayment(response: Response) {
    injectContext.store(LocationRetailKey.SUPPLIER_PAYMENT, ResponseContext.idFromResponse(response))
    injectContext.storeText(LocationRetailKey.SUPPLIER_PAYMENT_REFERENCE, response.jsonPath().getString("referenceNumber"))
  }
}
