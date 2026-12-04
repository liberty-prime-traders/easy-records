package app.myliberty.easy_records.cucumber.steps.locations

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.java.en.Then
import app.myliberty.easy_records.cross_tier.retail.product.search.common.ProductSearchParameters
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.OrganizationCoreKey
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import app.myliberty.easy_records.cucumber.support.rest.JsonSubsetMatcher
import app.myliberty.easy_records.cucumber.support.rest.SubsetOptions
import app.myliberty.easy_records.organizations.business.retail.product.api.ProductStatus
import app.myliberty.easy_records.support.TestConstants
import app.myliberty.easy_records.util.paging.PageRequest
import org.awaitility.Awaitility.await
import java.time.Duration
import kotlin.test.assertEquals

class CatalogSyncSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
) {
  private val objectMapper = jacksonObjectMapper()

  @Then("the catalog of location {string} should contain a product matching:")
  fun verifyOtherLocationCatalogContainsProduct(featureLocationName: String, expectedJson: String) {
    val locationId = injectContext.getNamed(OrganizationCoreKey.OTHER_LOCATION, featureLocationName)
    val ownLocationId = injectContext.find(PersistentKey.LOCATION)
    injectContext.persist(PersistentKey.LOCATION, locationId)
    try {
      verifyLocationCatalogContainsProduct(expectedJson)
    } finally {
      ownLocationId?.let { injectContext.persist(PersistentKey.LOCATION, it) }
    }
  }

  @Then("the location catalog should contain a product matching:")
  fun verifyLocationCatalogContainsProduct(expectedJson: String) {
    val expected = objectMapper.readTree(injectContext.inject(expectedJson))

    await().alias("No location catalog product matched $expected")
      .atMost(Duration.ofMillis(TestConstants.Timeouts.KAFKA_SYNC_MS))
      .pollInterval(Duration.ofMillis(TestConstants.Timeouts.KAFKA_POLL_INTERVAL_MS))
      .until {
        locationCatalogProducts().any { JsonSubsetMatcher.isJsonSubset(expected, it, SubsetOptions()) }
      }
  }

  @Then("the location catalog should hold {int} product(s)")
  fun verifyLocationCatalogSize(expectedCount: Int) {
    assertEquals(expectedCount, locationCatalogProducts().size)
  }

  private fun locationCatalogProducts(): List<JsonNode> {
    val searchBody = PageRequest(
      previousCursor = "",
      requestedSize = 50,
      parameters = ProductSearchParameters(statusList = ProductStatus.entries.toSet())
    )
    val body = objectMapper.readTree(apiClient.post("/secured/location-products/search", searchBody).asString())
    return body.path("contents").toList()
  }
}
