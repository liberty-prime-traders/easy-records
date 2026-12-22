@changes-modules @changes-organization-admins
Feature: Tax categories of a registered tax type
  As an organization admin
  I want each line item tax type to get its supported categories and a starting default
  So that a transaction level tax type is left without categories

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: A line item tax type gets a category row per supported category and a Standard default
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I GET from /secured/org-tax-type-categories/all
    Then the response status should be 200
    And response list size is 4
    And response contains details:
      """json
      [
        {"taxCategory": "STANDARD", "currentDefault": true, "usedBy": []},
        {"taxCategory": "REDUCED", "currentDefault": false, "usedBy": []},
        {"taxCategory": "ZERO_RATED", "currentDefault": false, "usedBy": []},
        {"taxCategory": "EXEMPT", "currentDefault": false, "usedBy": []}
      ]
      """
    And Org_Tax_Type_Category table should have exactly 4 records in database
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: Registering a transaction level tax type creates no tax categories and no default
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a transaction level tax type named "TOT" exists
    And the tax type "TOT" applies in the jurisdiction "Kenya"
    And a payable tax account named "TOT Payable" exists
    When the organization has registered "Kenya - TOT" with payable "TOT Payable"
    Then Org_Jurisdiction_Tax_Type table should have exactly 1 records in database
    And Org_Tax_Type_Category table should have no records in database
    And Org_Tax_Type_Default_Category table should have no records in database
    And I GET from /secured/org-tax-type-categories/all
    And response list size is 0

  Scenario: A default tax category is refused for a transaction level tax type
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a transaction level tax type named "TOT" exists
    And the tax type "TOT" applies in the jurisdiction "Kenya"
    And a payable tax account named "TOT Payable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - TOT}}",
          "payableAccountCode": "{{taxAccount:TOT Payable}}",
          "defaultTaxCategory": "STANDARD"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Kenya - TOT applies to the whole transaction, so it has no default tax category"
    And Org_Jurisdiction_Tax_Type table should have no records in database
    And Org_Tax_Type_Category table should have no records in database

  Scenario: The default of a transaction level tax type cannot be changed
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a transaction level tax type named "TOT" exists
    And the tax type "TOT" applies in the jurisdiction "Kenya"
    And a payable tax account named "TOT Payable" exists
    And the organization has registered "Kenya - TOT" with payable "TOT Payable"
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - TOT}}",
        "taxCategory": "STANDARD",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "This tax type applies to the whole transaction, so it has no default tax category"
    And Org_Tax_Type_Default_Category table should have no records in database

  Scenario: Standard and Reduced are offered only while they have a current or future rate
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I GET from /secured/org-tax-type-categories/all
    Then the response status should be 200
    And response contains details:
      """json
      [
        {"taxCategory": "STANDARD", "offered": false, "currentRatePercentage": null},
        {"taxCategory": "REDUCED", "offered": false, "currentRatePercentage": null},
        {"taxCategory": "ZERO_RATED", "offered": true, "currentRatePercentage": null},
        {"taxCategory": "EXEMPT", "offered": true, "currentRatePercentage": null}
      ]
      """
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2020-01-01"
      }
      """
    When I GET from /secured/org-tax-type-categories/all
    Then the response status should be 200
    And response contains details:
      """json
      [
        {"taxCategory": "STANDARD", "offered": true, "currentRatePercentage": 16},
        {"taxCategory": "REDUCED", "offered": false, "currentRatePercentage": null},
        {"taxCategory": "ZERO_RATED", "offered": true, "currentRatePercentage": null},
        {"taxCategory": "EXEMPT", "offered": true, "currentRatePercentage": null}
      ]
      """
