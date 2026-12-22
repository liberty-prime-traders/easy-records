@changes-modules @changes-organization-admins
Feature: Default tax category of a tax type
  As an organization admin
  I want to schedule, correct and cancel the default category of a line item tax type
  So that the right category applies from the day I choose

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: The default of a line item tax type cannot start in the past
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2020-01-01"
      }
      """
    Then the response status should be 400
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: Changing the default of a line item tax type ends the open default the day before
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response list size is 2
    And response contains details:
      """json
      [
        {
          "taxCategory": "REDUCED",
          "status": "FUTURE",
          "startDate": "2030-01-01",
          "endDate": null
        },
        {
          "taxCategory": "STANDARD",
          "status": "CURRENT",
          "endDate": "2029-12-31"
        }
      ]
      """
    And Org_Tax_Type_Default_Category table should have exactly 2 records in database
    When I GET from /secured/org-tax-type-default-categories/all
    Then the response status should be 200
    And response list size is 2

  Scenario: Deleting the future default reopens the default before it
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    When I DELETE the FUTURE default tax category of "Kenya - VAT"
    Then the response status should be 200
    And response list size is 1
    And response contains details:
      """json
      [
        {
          "taxCategory": "STANDARD",
          "status": "CURRENT",
          "endDate": null
        }
      ]
      """
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database
    When I GET from /secured/org-tax-type-default-categories/all
    Then the response status should be 200
    And response list size is 1
    And response contains details:
      """json
      [
        {
          "taxCategory": "STANDARD",
          "status": "CURRENT",
          "endDate": null
        }
      ]
      """

  Scenario: A default that is already in effect cannot be deleted
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I DELETE the CURRENT default tax category of "Kenya - VAT"
    Then the response status should be 400
    And the response error message should be "A default that has started can't be deleted. Schedule a new one instead."
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database
    When I GET from /secured/org-tax-type-default-categories/all
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "taxCategory": "STANDARD",
          "status": "CURRENT",
          "endDate": null
        }
      ]
      """

  Scenario: Setting the default tax types again leaves the existing defaults alone
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I POST to /secured/admin-data/org-tax-type-default-category/backfill
    Then the response status should be 204
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database
    And Org_Tax_Type_Category table should have exactly 4 records in database

  Scenario: The default cannot change to a category that has no rate yet
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The default tax category can't be changed yet."
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: The default of an inactive registration cannot be changed
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "status": "INACTIVE"}
      """
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "This tax is not active."
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: The default cannot start after the only rate of its category has ended
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2032-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The default tax category can't be changed yet."
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: The default cannot start while a gap between two rates of its category lies ahead
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    And the tax rate "Reduced later" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced later",
        "ratePercentage": 9,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2031-06-01"
      }
      """
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "startDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The default tax category can't be changed yet."
    And Org_Tax_Type_Default_Category table should have exactly 1 records in database

  Scenario: A category that needs no rate can become the default without one
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I POST to /secured/org-tax-type-default-categories with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "ZERO_RATED",
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And Org_Tax_Type_Default_Category table should have exactly 2 records in database

  Scenario: A default whose category has no rate in force today is flagged until one is added
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I GET from /secured/org-tax-type-default-categories/all
    Then the response status should be 200
    And response contains details:
      """json
      [{"taxCategory": "STANDARD", "status": "CURRENT", "rateIsMissing": true}]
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
    When I GET from /secured/org-tax-type-default-categories/all
    Then the response status should be 200
    And response contains details:
      """json
      [{"taxCategory": "STANDARD", "status": "CURRENT", "rateIsMissing": false}]
      """
