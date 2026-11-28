package app.myliberty.easy_records.cucumber.steps.locations.retail.sale

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import app.myliberty.easy_records.cucumber.support.context.TransientKey
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineRepository
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactInsertDto
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactType
import app.myliberty.easy_records.organizations.business.core.contact.api.IdentityType
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.AdjustmentReasonEntity
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.AdjustmentReasonRepository
import io.cucumber.java.en.Given
import java.math.BigDecimal
import java.util.UUID

class SaleSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val adjustmentReasonRepository: AdjustmentReasonRepository,
  private val saleLineRepository: SaleLineRepository,
  private val schemaScopedRunner: SchemaScopedRunner
) {

  // No endpoint lists adjustment reasons, so the seeded row is read from the organization schema.
  @Given("the adjustment reason {string} is remembered")
  fun rememberAdjustmentReason(reasonName: String) {
    val reasonId = schemaScopedRunner.run(AdjustmentReasonEntity::class.java) {
      adjustmentReasonRepository.findAll().single { it.name == reasonName }.id!!
    }
    injectContext.storeNamed(TransientKey.ADJUSTMENT_REASON, reasonName, reasonId)
  }

  // Loan features already own "a customer named {string} exists" and keep the contact under CONTACT; sales need named keys.
  @Given("a sale customer named {string} exists")
  fun createCustomer(companyName: String) {
    val customerInsertDto = ContactInsertDto(
      contactTypes = setOf(ContactType.CUSTOMER),
      identityType = IdentityType.ORGANIZATION,
      companyName = companyName
    )
    val response = apiClient.post("/secured/contacts", customerInsertDto)
    check(response.statusCode == 200) { "Failed to create customer '$companyName': ${response.asString()}" }
    val customerId = ResponseContext.idFromResponse(response)
    val customerReference = response.jsonPath().getString("referenceNumber")
    injectContext.store(TransientKey.CUSTOMER, customerId)
    injectContext.storeText(TransientKey.CUSTOMER_REFERENCE, customerReference)
    injectContext.storeNamed(TransientKey.CUSTOMER, companyName, customerId)
    injectContext.storeNamedText(TransientKey.CUSTOMER_REFERENCE, companyName, customerReference)
  }

  @Given("the location product {string} is priced at {string}")
  fun priceLocationProduct(locationProductId: String, salePrice: String) {
    val response = apiClient.put(
      "/secured/location-products",
      mapOf(
        "id" to injectContext.inject(locationProductId),
        "defaultSalePrice" to BigDecimal(salePrice)
      )
    )
    check(response.statusCode == 200) { "Failed to price '$locationProductId': ${response.asString()}" }
  }

  @Given("a sale session for {string} has {string} of {string}")
  fun startSessionWithLine(customerId: String, quantity: String, locationProductId: String) {
    val startResponse = apiClient.post(
      "/secured/sale-sessions", mapOf("contactId" to injectContext.injectId(customerId))
    )
    check(startResponse.statusCode == 200) { "Failed to start a sale session: ${startResponse.asString()}" }
    injectContext.store(TransientKey.SALE_SESSION, ResponseContext.idFromResponse(startResponse))
    val lineResponse = apiClient.put(
      "/secured/sale-sessions/${injectContext.get(TransientKey.SALE_SESSION)}/lines",
      mapOf(
        "additions" to listOf(
          mapOf(
            "locationProductId" to injectContext.inject(locationProductId),
            "quantity" to BigDecimal(quantity)
          )
        )
      )
    )
    check(lineResponse.statusCode == 200) { "Failed to add the line: ${lineResponse.asString()}" }
  }

  @Given("the sale session has a payment of {string} with {string}")
  fun addSessionPayment(amount: String, paymentMethodId: String) {
    val response = apiClient.post(
      "/secured/sale-sessions/${injectContext.get(TransientKey.SALE_SESSION)}/payments",
      mapOf(
        "paymentMethodId" to injectContext.inject(paymentMethodId),
        "amount" to BigDecimal(amount)
      )
    )
    check(response.statusCode == 200) { "Failed to add the payment: ${response.asString()}" }
  }

  @Given("the sale session is confirmed")
  fun confirmSession() = commitSession("confirm")

  @Given("the sale session is saved as a draft")
  fun saveSessionAsDraft() = commitSession("draft")

  @Given("the sale is voided with reason {string}")
  fun voidSale(reason: String) {
    val startResponse = apiClient.post("/secured/sale-sessions", mapOf("saleId" to injectContext.get(TransientKey.SALE)))
    check(startResponse.statusCode == 200) { "Failed to open the sale: ${startResponse.asString()}" }
    val voidResponse = apiClient.post(
      "/secured/sale-sessions/${ResponseContext.idFromResponse(startResponse)}/void", mapOf("reason" to reason)
    )
    check(voidResponse.statusCode == 200) { "Failed to void the sale: ${voidResponse.asString()}" }
  }

  private fun commitSession(action: String) {
    val response = apiClient.post("/secured/sale-sessions/${injectContext.get(TransientKey.SALE_SESSION)}/$action")
    check(response.statusCode == 200) { "Failed to $action the sale session: ${response.asString()}" }
    val saleId = UUID.fromString(response.jsonPath().getString("saleId"))
    injectContext.store(TransientKey.SALE, saleId)
    injectContext.storeText(TransientKey.SALE_REFERENCE, response.jsonPath().getString("referenceNumber"))
    rememberSaleLineReferences(saleId)
  }

  // No response carries a sale line's id or reference, but reservations, stock movements and preview rows quote them.
  private fun rememberSaleLineReferences(saleId: UUID) {
    val saleLines = schemaScopedRunner.run(SaleLineEntity::class.java) {
      saleLineRepository.findBySaleIdInOrderByCreatedOnAscIdAsc(listOf(saleId))
        .map { saleLine -> saleLine.id!! to saleLine.requiredReference() }
    }
    saleLines.forEach { (saleLineId, saleLineReference) ->
      injectContext.store(TransientKey.SALE_LINE, saleLineId)
      injectContext.storeText(TransientKey.SALE_LINE_REFERENCE, saleLineReference)
    }
  }
}
