package app.myliberty.easy_records.cucumber.steps.platform

import io.cucumber.java.en.Given
import app.myliberty.easy_records.cucumber.fixtures.organizations.core.OrganizationAccessFixtureBuilder
import app.myliberty.easy_records.cucumber.support.context.AuthContext
import app.myliberty.easy_records.support.TestConstants

class AuthenticationSteps(
  private val authContext: AuthContext,
  private val organizationAccessFixtureBuilder: OrganizationAccessFixtureBuilder,
) {

  @Given("I am authenticated as an organization user")
  fun authenticateAsUser() {
    authContext.authToken = TestConstants.Tokens.ORG_USER
  }

  @Given("I am authenticated as the user {string}")
  fun authenticateAsNamedUser(userEmail: String) {
    val userId = organizationAccessFixtureBuilder.userIdOf(userEmail)
    authContext.authToken = TestConstants.Tokens.USER_ID_PREFIX + userId
  }

  @Given("I am authenticated as a platform admin")
  fun authenticateAsPlatformAdmin() {
    authContext.authenticateAsPlatformAdmin()
  }

}
