@changes-modules
Feature: Organization pricing
  As an organization admin
  I want to say whether the prices I enter include tax, for what I sell and what I buy
  So that a change takes effect on its start date and earlier dates keep reading prices the old way

  Background:
    Given I am authenticated as a platform admin
    And sale prices are entered including tax
    And purchase prices are entered including tax

  Scenario: Each module the organization holds gets one card for its direction
    When I GET from /secured/org-pricing
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      [
        {
          "module": "INVENTORY_MANAGEMENT",
          "direction": "INPUT",
          "heading": "Prices you pay",
          "currentPriceBasis": "INCLUDES_TAX"
        },
        {
          "module": "SALES",
          "direction": "OUTPUT",
          "heading": "Prices you charge",
          "currentPriceBasis": "INCLUDES_TAX"
        }
      ]
      """

  Scenario: Changing sale prices to exclude tax ends the earlier row the day before and leaves purchases alone
    When I POST to /secured/org-pricing with payload:
      """json
      {"module": "SALES", "direction": "OUTPUT", "priceBasis": "EXCLUDES_TAX", "startDate": "2030-01-01"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"module": "SALES", "direction": "OUTPUT", "heading": "Prices you charge", "currentPriceBasis": "INCLUDES_TAX"}
      """
    And Org_Default_Price_Basis should match example:
      """json
      [
        {
          "module": "SALES",
          "direction": "OUTPUT",
          "priceBasis": "INCLUDES_TAX",
          "startDate": "2000-01-01",
          "endDate": "2029-12-31"
        },
        {
          "module": "SALES",
          "direction": "OUTPUT",
          "priceBasis": "EXCLUDES_TAX",
          "startDate": "2030-01-01",
          "endDate": null
        },
        {
          "module": "INVENTORY_MANAGEMENT",
          "direction": "INPUT",
          "priceBasis": "INCLUDES_TAX",
          "endDate": null
        }
      ]
      """
