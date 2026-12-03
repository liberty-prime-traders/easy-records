package app.myliberty.easy_records.cucumber.steps.locations.retail.stock

import app.myliberty.easy_records.cross_tier.retail.product.search.common.ProductSearchParameters
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.AsyncPosting
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import app.myliberty.easy_records.util.paging.PageRequest
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.assertEquals

// The location product only exists once the catalog consumer has synced the organization product, hence the poll.
class LocationProductSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext
) {

  private val objectMapper = jacksonObjectMapper()

  @Given("the location product named {string} is available")
  fun rememberLocationProduct(productName: String) {
    AsyncPosting.untilAsserted("location product named $productName in the catalog") {
      val locationProduct = locationProductNamed(productName)
      val locationProductId = UUID.fromString(locationProduct.path("id").asText())
      val locationProductReference = locationProduct.path("referenceNumber").asText()
      injectContext.store(LocationRetailKey.LOCATION_PRODUCT, locationProductId)
      injectContext.storeNamed(LocationRetailKey.LOCATION_PRODUCT, productName, locationProductId)
      injectContext.storeNamedText(LocationRetailKey.LOCATION_PRODUCT_REFERENCE, productName, locationProductReference)
    }
  }

  @Given("the location product {string} is deactivated")
  fun deactivate(locationProductToken: String) {
    val locationProductId = injectContext.injectId(locationProductToken)
    val response = apiClient.put("/secured/location-products/$locationProductId/deactivate")
    check(response.statusCode == 200) { "Failed to deactivate '$locationProductId': ${response.asString()}" }
  }

  @Then("the location product named {string} should have {string} on hand")
  fun verifyOnHand(productName: String, expectedQuantity: String) {
    AsyncPosting.untilAsserted("stock on hand of $productName") {
      val actualQuantity = BigDecimal(locationProductNamed(productName).path("stockBalance").asText())
      val mismatchMessage = "on hand of $productName was $actualQuantity"
      assertEquals(0, BigDecimal(expectedQuantity).compareTo(actualQuantity), mismatchMessage)
    }
  }

  @Then("the location product named {string} should have {string} on hand at the location {string}")
  fun verifyOnHandAtOtherLocation(productName: String, expectedQuantity: String, otherLocationToken: String) {
    val otherLocationId = injectContext.injectId(otherLocationToken)
    val ownLocationId = injectContext.find(PersistentKey.LOCATION)
    injectContext.persist(PersistentKey.LOCATION, otherLocationId)
    try {
      verifyOnHand(productName, expectedQuantity)
    } finally {
      ownLocationId?.let { injectContext.persist(PersistentKey.LOCATION, it) }
    }
  }

  @Then("the location product named {string} should show {string} on hand")
  fun verifyOnHandBreakdown(productName: String, expectedBreakdown: String) {
    AsyncPosting.untilAsserted("stock breakdown of $productName") {
      val actualBreakdown = locationProductNamed(productName).path("stockBalanceBreakdown").asText()
      assertEquals(expectedBreakdown, actualBreakdown, "stock breakdown of $productName")
    }
  }

  @Then("the location product named {string} should show {string} as its opening stock costing {string}")
  fun verifyOpeningStock(productName: String, expectedBreakdown: String, expectedTotalCost: String) {
    AsyncPosting.untilAsserted("opening stock of $productName") {
      val locationProduct = locationProductNamed(productName)
      val actualBreakdown = locationProduct.path("openingStockBreakdown").asText()
      assertEquals(expectedBreakdown, actualBreakdown, "breakdown of $productName")
      assertEquals(
        0,
        BigDecimal(expectedTotalCost).compareTo(locationProduct.path("openingStockTotalCost").decimalValue()),
        "total cost of the opening stock of $productName"
      )
      assertEquals(
        injectContext.inject("{{openingStockId}}"),
        locationProduct.path("openingStockId").asText(),
        "opening stock id of $productName"
      )
    }
  }

  private fun locationProductNamed(productName: String): JsonNode {
    val searchBody = PageRequest(
      previousCursor = "",
      requestedSize = 50,
      parameters = ProductSearchParameters(statusList = ProductStatus.entries.toSet())
    )
    val response = apiClient.post("/secured/location-products/search", searchBody)
    check(response.statusCode == 200) { "location product search answered ${response.statusCode}" }
    val matches = objectMapper.readTree(response.asString()).path("contents")
      .filter { it.path("productName").asText() == productName }
    assertEquals(1, matches.size, "location products named '$productName' in the catalog")
    return matches.single()
  }
}
