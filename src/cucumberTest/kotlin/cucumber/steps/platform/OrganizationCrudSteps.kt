package app.myliberty.easy_records.cucumber.steps.platform

import io.cucumber.java.en.When
import app.myliberty.easy_records.cucumber.support.ApiClient

class OrganizationCrudSteps(
  private val apiClient: ApiClient
) {

  @When("I get all organizations")
  fun getAllOrganizations() {
    apiClient.get("/secured/organizations")
  }

}
