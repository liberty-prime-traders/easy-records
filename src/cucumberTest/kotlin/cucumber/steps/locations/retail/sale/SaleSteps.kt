package app.myliberty.easy_records.cucumber.steps.locations.retail.sale

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.OrganizationCoreKey
import app.myliberty.easy_records.cucumber.support.context.OrganizationRetailKey
import app.myliberty.easy_records.locations.business.retail.sale.SaleEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineRepository
import app.myliberty.easy_records.locations.business.retail.sale.SaleRepository
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactInsertDto
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactType
import app.myliberty.easy_records.organizations.business.core.contact.api.IdentityType
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.AdjustmentReasonEntity
import app.myliberty.easy_records.organizations.business.retail.adjustment_reason.AdjustmentReasonRepository
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import java.math.BigDecimal
import java.util.UUID

class SaleSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val adjustmentReasonRepository: AdjustmentReasonRepository,
  private val saleLineRepository: SaleLineRepository,
  private val saleRepository: SaleRepository,
  private val schemaScopedRunner: SchemaScopedRunner
) {

  private var lineNameByLocationProductId: Map<UUID, String> = emptyMap()

  // No endpoint lists adjustment reasons, so the seeded row is read from the organization schema.
  @Given("the adjustment reason {string} is remembered")
  fun rememberAdjustmentReason(reasonName: String) {
    val reasonId = schemaScopedRunner.run(AdjustmentReasonEntity::class.java) {
      adjustmentReasonRepository.findAll().single { it.name == reasonName }.id!!
    }
    injectContext.storeNamed(OrganizationRetailKey.ADJUSTMENT_REASON, reasonName, reasonId)
  }

  @Given("the id of the sale with reference {string} is remembered as {string}")
  fun rememberSaleIdByReference(saleReference: String, keyName: String) {
    val referenceNumber = injectContext.inject(saleReference)
    val saleEntity = schemaScopedRunner.run(SaleEntity::class.java) {
      saleRepository.findByReferenceNumber(referenceNumber)
    }
    val saleId = checkNotNull(saleEntity?.id) { "No sale with reference $referenceNumber" }
    injectContext.rememberText(keyName, saleId.toString())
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
    injectContext.store(OrganizationCoreKey.CUSTOMER, customerId)
    injectContext.storeText(OrganizationCoreKey.CUSTOMER_REFERENCE, customerReference)
    injectContext.storeNamed(OrganizationCoreKey.CUSTOMER, companyName, customerId)
    injectContext.storeNamedText(OrganizationCoreKey.CUSTOMER_REFERENCE, companyName, customerReference)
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
    startSession(customerId)
    val lineResponse = apiClient.put(
      "/secured/sale-sessions/${injectContext.get(LocationRetailKey.SALE_SESSION)}/lines",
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

  // The optional "unit" column sells the line in that unit. The optional "line" column names a row, so the confirmed or
  // drafted sale offers {{saleLineId:NAME}} and {{saleLineReference:NAME}}; rows are matched to sale lines by product.
  @Given("a sale session for {string} has lines:")
  fun startSessionWithLines(customerId: String, saleLinesTable: DataTable) {
    val saleLineRows = saleLinesTable.asMaps()
    val locationProductIds = saleLineRows.map { saleLineRow -> injectContext.injectId(saleLineRow.getValue("product")) }
    check(locationProductIds.distinct().size == locationProductIds.size) {
      "A sale line cannot be named when a product appears twice in the table"
    }
    startSession(customerId)
    val sessionLinesPath = "/secured/sale-sessions/${injectContext.get(LocationRetailKey.SALE_SESSION)}/lines"
    val additionResponse = apiClient.put(
      sessionLinesPath,
      mapOf(
        "additions" to saleLineRows.mapIndexed { index, saleLineRow ->
          mapOf(
            "locationProductId" to locationProductIds[index],
            "quantity" to BigDecimal(saleLineRow.getValue("quantity"))
          )
        }
      )
    )
    check(additionResponse.statusCode == 200) { "Failed to add the lines: ${additionResponse.asString()}" }
    val lineUpdates = saleLineRows.mapIndexedNotNull { index, saleLineRow ->
      val unit = saleLineRow["unit"]
      if (unit.isNullOrBlank()) return@mapIndexedNotNull null
      val addedLineTransientId = additionResponse.jsonPath().getString("saleLines[$index].identity.transientId")
      mapOf(
        "identity" to mapOf("transientId" to addedLineTransientId),
        "quantity" to BigDecimal(saleLineRow.getValue("quantity")),
        "unitId" to injectContext.inject(unit),
        "unitPriceOverride" to null
      )
    }
    if (lineUpdates.isNotEmpty()) {
      val updateResponse = apiClient.put(sessionLinesPath, mapOf("updates" to lineUpdates))
      check(updateResponse.statusCode == 200) { "Failed to set the line units: ${updateResponse.asString()}" }
    }
    lineNameByLocationProductId = saleLineRows.indices
      .filter { index -> saleLineRows[index]["line"].isNullOrBlank().not() }
      .associate { index -> locationProductIds[index] to saleLineRows[index].getValue("line") }
  }

  @Given("the sale session has a payment of {string} with {string}")
  fun addSessionPayment(amount: String, paymentMethodId: String) {
    val response = apiClient.post(
      "/secured/sale-sessions/${injectContext.get(LocationRetailKey.SALE_SESSION)}/payments",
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
    val saleId = injectContext.get(LocationRetailKey.SALE)
    val startResponse = apiClient.post("/secured/sale-sessions", mapOf("saleId" to saleId))
    check(startResponse.statusCode == 200) { "Failed to open the sale: ${startResponse.asString()}" }
    val voidResponse = apiClient.post(
      "/secured/sale-sessions/${ResponseContext.idFromResponse(startResponse)}/void", mapOf("reason" to reason)
    )
    check(voidResponse.statusCode == 200) { "Failed to void the sale: ${voidResponse.asString()}" }
  }

  private fun commitSession(action: String) {
    val response = apiClient.post("/secured/sale-sessions/${injectContext.get(LocationRetailKey.SALE_SESSION)}/$action")
    check(response.statusCode == 200) { "Failed to $action the sale session: ${response.asString()}" }
    val saleId = UUID.fromString(response.jsonPath().getString("saleId"))
    injectContext.store(LocationRetailKey.SALE, saleId)
    injectContext.storeText(LocationRetailKey.SALE_REFERENCE, response.jsonPath().getString("referenceNumber"))
    rememberSaleLineReferences(saleId)
  }

  private fun startSession(customerId: String) {
    val startResponse = apiClient.post(
      "/secured/sale-sessions", mapOf("contactId" to injectContext.injectId(customerId))
    )
    check(startResponse.statusCode == 200) { "Failed to start a sale session: ${startResponse.asString()}" }
    injectContext.store(LocationRetailKey.SALE_SESSION, ResponseContext.idFromResponse(startResponse))
  }

  // No response carries a sale line's id or reference, but reservations, stock movements and preview rows quote them.
  private fun rememberSaleLineReferences(saleId: UUID) {
    val saleLines = schemaScopedRunner.run(SaleLineEntity::class.java) {
      saleLineRepository.findBySaleIdInOrderByCreatedOnAscIdAsc(listOf(saleId))
        .map { saleLine -> RememberedSaleLine(saleLine.id!!, saleLine.requiredReference(), saleLine.locationProductId) }
    }
    saleLines.forEach { saleLine ->
      injectContext.store(LocationRetailKey.SALE_LINE, saleLine.saleLineId)
      injectContext.storeText(LocationRetailKey.SALE_LINE_REFERENCE, saleLine.saleLineReference)
      lineNameByLocationProductId[saleLine.locationProductId]?.let { lineName ->
        injectContext.storeNamed(LocationRetailKey.SALE_LINE, lineName, saleLine.saleLineId)
        injectContext.storeNamedText(LocationRetailKey.SALE_LINE_REFERENCE, lineName, saleLine.saleLineReference)
      }
    }
    lineNameByLocationProductId = emptyMap()
  }

  private data class RememberedSaleLine(
    val saleLineId: UUID,
    val saleLineReference: String,
    val locationProductId: UUID
  )
}
