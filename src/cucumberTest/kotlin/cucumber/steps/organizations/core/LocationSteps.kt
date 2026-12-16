package app.myliberty.easy_records.cucumber.steps.organizations.core

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.java.en.Given
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.CucumberWorker
import app.myliberty.easy_records.cucumber.support.cleanup.TestDatabaseCleaner
import app.myliberty.easy_records.cucumber.support.context.AuthContext
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.LocationRetailKey
import app.myliberty.easy_records.cucumber.support.context.OrganizationCoreKey
import app.myliberty.easy_records.cucumber.support.context.PersistentKey
import app.myliberty.easy_records.cucumber.support.initialization.BoilerPlateDataInitializer
import app.myliberty.easy_records.organizations.business.core.location.api.LocationInsertDto
import app.myliberty.easy_records.organizations.business.core.location.api.LocationType
import app.myliberty.easy_records.util.business.SchemaNameGenerator
import java.util.UUID

class LocationSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val authContext: AuthContext,
  private val testDatabaseCleaner: TestDatabaseCleaner,
  private val boilerPlateDataInitializer: BoilerPlateDataInitializer,
) {
  private val objectMapper = jacksonObjectMapper()

  // The id is stored as {{otherLocationId:<featureLocationName>}} and the display name as {{locationName:<featureLocationName>}}.
  @Given("a location named {string} exists")
  fun ensureLocationExists(featureLocationName: String) {
    ensureLocationOfType(featureLocationName, LocationType.SHOP)
  }

  @Given("a store location named {string} exists")
  fun ensureStoreLocationExists(featureLocationName: String) {
    ensureLocationOfType(featureLocationName, LocationType.STORE)
  }

  // Locations cannot be deleted and the reset keeps them, so each is created once and then found by name.
  private fun ensureLocationOfType(featureLocationName: String, locationType: LocationType) {
    val locationName = CucumberWorker.displayName(featureLocationName)
    val existingLocationId = findLocationId(locationName)
    if (existingLocationId == null) {
      createLocation(locationName, locationType)
    }
    val locationId = checkNotNull(existingLocationId ?: findLocationId(locationName)) { "No location named '$locationName'" }
    boilerPlateDataInitializer.ensureDefaultLocationMembers(locationId)
    injectContext.storeNamed(OrganizationCoreKey.OTHER_LOCATION, featureLocationName, locationId)
    injectContext.storeNamedText(LocationRetailKey.LOCATION_NAME, featureLocationName, locationName)
  }

  private fun createLocation(locationName: String, locationType: LocationType) {
    val response = authContext.runAsPlatformAdmin {
      apiClient.post("/secured/locations", LocationInsertDto(locationType = locationType, name = locationName))
    }
    check(response.statusCode == 200) { "Failed to create location '$locationName': ${response.asString()}" }
    testDatabaseCleaner.addSchemaToClean(SchemaNameGenerator.generateSchemaName(locationName, "loc"))
  }

  // The reset removes organization membership, so the organization user cannot list locations; the platform endpoint can.
  private fun findLocationId(locationName: String): UUID? {
    val organizationId = injectContext.get(PersistentKey.ORGANIZATION)
    val response = authContext.runAsPlatformAdmin {
      apiClient.get("/secured/organizations/$organizationId/locations")
    }
    check(response.statusCode == 200) { "GET locations of organization answered ${response.statusCode}: '${response.asString()}'" }
    return objectMapper.readTree(response.asString())
      .firstOrNull { it.path("name").asText() == locationName }
      ?.path("id")?.asText()?.let(UUID::fromString)
  }
}
