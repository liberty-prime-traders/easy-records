Feature: Tax types
  As a platform admin
  I want to see the taxes the platform can apply
  So that I know each tax's recovery, application level and triggers, which the product fixes in code

  Background:
    Given I am authenticated as a platform admin

  Scenario: Tax types list with their settings
    Given a tax type named "VAT" exists
    When I GET from /secured/tax-types
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "name": "VAT",
          "description": "Value added tax",
          "calculationMethod": "PERCENTAGE",
          "taxRecoveryType": "RECOVERABLE",
          "taxApplicationLevel": "LINE_ITEM",
          "taxTriggers": ["SALE", "DELIVERY"]
        }
      ]
      """
    And Tax_Type should match example:
      """json
      {
        "name": "VAT",
        "description": "Value added tax",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "taxTriggers": ["SALE", "DELIVERY"]
      }
      """
