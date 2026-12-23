package app.myliberty.easy_records.cucumber.steps.locations.core

import io.cucumber.java.en.Given
import app.myliberty.easy_records.cucumber.fixtures.locations.core.LocationAccessFixtureBuilder
import app.myliberty.easy_records.cucumber.fixtures.organizations.core.OrganizationAccessFixtureBuilder
import app.myliberty.easy_records.util.enums.EsrRole

class LocationAccessSteps(
  private val organizationAccessFixtureBuilder: OrganizationAccessFixtureBuilder,
  private val locationAccessFixtureBuilder: LocationAccessFixtureBuilder,
) {

  @Given("the location user {string} has the location role {string}")
  fun userHasLocationRole(userEmail: String, roleName: String) {
    val userId = organizationAccessFixtureBuilder.userIdOf(userEmail)
    locationAccessFixtureBuilder.grantRole(userId, EsrRole.valueOf(roleName))
  }
}
