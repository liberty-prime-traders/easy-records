@changes-modules
Feature: Tax rates
  As an organization admin
  I want to set the rates a registered tax type charges over time
  So that each sale is taxed at the rate in force on its date

  Background:
    Given I am authenticated as a platform admin
    And the module TAXES is active
    And a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"

  Scenario: An organization starts with no tax rates
    When I GET from /secured/tax-rates
    Then the response status should be 200
    And response list size is 0

  Scenario: A percentage rate is created under a registered tax type
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"taxLabel": "Kenya - VAT", "name": "Standard", "ratePercentage": 16}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "ratePercentage": 16}]
      """

  Scenario: A listed rate shows its tax label and that its registration is active
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I GET from /secured/tax-rates
    Then the response status should be 200
    And response list size is 1
    And response contains details:
      """json
      [{"taxLabel": "Kenya - VAT", "name": "Standard", "parentIsActive": true}]
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}]
      """

  Scenario: A rate reports its registration as inactive once the registration is stopped
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "status": "INACTIVE"}
      """
    And I GET from /secured/tax-rates
    Then the response status should be 200
    And response contains details:
      """json
      [{"name": "Standard", "parentIsActive": false}]
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}]
      """

  Scenario: A rate cannot be created under a registration that is inactive
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "status": "INACTIVE"}
      """
    And I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "This tax is not active."
    And Tax_Rate table should have no records in database

  Scenario: A rate of a registration that is inactive cannot be changed
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    And I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "status": "INACTIVE"}
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "name": "Reduced"}
      """
    Then the response status should be 400
    And the response error message should be "This tax is not active."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "startDate": "2030-01-01", "endDate": null}]
      """

  Scenario: A rate must belong to an existing registration
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "00000000-0000-0000-0000-000000000001",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "Org jurisdiction tax type not found"
    And Tax_Rate table should have no records in database

  Scenario Outline: A percentage rate outside 0 to 100 is rejected
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": <ratePercentage>,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "<expectedMessage>"
    And Tax_Rate table should have no records in database

    Examples:
      | ratePercentage | expectedMessage                                                |
      | 101            | The rate percentage can't be more than 100. Enter 100 or less. |
      | -5             | The rate percentage can't be negative. Enter 0 or more.        |

  Scenario: A percentage tax type requires a percentage rate
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "Enter the rate percentage for this tax."
    And Tax_Rate table should have no records in database

  Scenario: A percentage tax type rejects a flat amount
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "rateFlatAmount": 5,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "This tax is charged as a percentage, so leave the flat amount empty."
    And Tax_Rate table should have no records in database

  Scenario: A fixed value tax type requires a flat amount
    Given a fixed value tax type named "Stamp Duty" exists
    And the tax type "Stamp Duty" applies in the jurisdiction "Kenya"
    And the organization has registered "Kenya - Stamp Duty" with payable "VAT Payable"
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Stamp Duty}}",
        "name": "Stamp",
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "Enter the flat amount for this tax."
    And Tax_Rate table should have no records in database

  Scenario: A fixed value rate stores its flat amount
    Given a fixed value tax type named "Stamp Duty" exists
    And the tax type "Stamp Duty" applies in the jurisdiction "Kenya"
    And the organization has registered "Kenya - Stamp Duty" with payable "VAT Payable"
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Stamp Duty}}",
        "name": "Stamp",
        "rateFlatAmount": 5.5,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Stamp", "rateFlatAmount": 5.5}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Stamp", "rateFlatAmount": 5.5}]
      """

  Scenario: A fixed value tax type rejects a percentage rate
    Given a fixed value tax type named "Stamp Duty" exists
    And the tax type "Stamp Duty" applies in the jurisdiction "Kenya"
    And the organization has registered "Kenya - Stamp Duty" with payable "VAT Payable"
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Stamp Duty}}",
        "name": "Stamp",
        "ratePercentage": 10,
        "rateFlatAmount": 5.5,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "This tax is charged as a flat amount, so leave the rate percentage empty."
    And Tax_Rate table should have no records in database

  Scenario: A tax cannot be both billed separately and included in the taxable amount
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": true,
        "taxIsIncludedInTaxableAmount": true,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "A tax can't be both included in the amount and billed separately. Choose one."
    And Tax_Rate table should have no records in database

  Scenario: A rate needs a name
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "Enter a name for the rate."
    And Tax_Rate table should have no records in database

  Scenario: A rate cannot be created with an end date in the past
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2019-01-01",
        "endDate": "2020-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The end date has already passed. Choose today or a later date."
    And Tax_Rate table should have no records in database

  Scenario: A rate must start before it ends
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-07-01",
        "endDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The start date must be before the end date. Choose a later end date."
    And Tax_Rate table should have no records in database

  Scenario: Line item rates of the same category and name cannot overlap
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 18,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "These dates overlap another rate."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "startDate": "2030-01-01"}]
      """

  Scenario: Line item rates of the same category cannot overlap whatever their names
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Reduced",
        "ratePercentage": 5,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "These dates overlap another rate."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "startDate": "2030-01-01"}]
      """

  Scenario: Transaction level rates cannot overlap whatever their names
    Given a transaction level tax type named "Service Charge" exists
    And the tax type "Service Charge" applies in the jurisdiction "Kenya"
    And the organization has registered "Kenya - Service Charge" with payable "VAT Payable"
    And the tax rate "Service Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Service Charge}}",
        "name": "Standard",
        "ratePercentage": 10,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Service Charge}}",
        "name": "Reduced",
        "ratePercentage": 5,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "These dates overlap another rate."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "startDate": "2030-01-01"}]
      """

  Scenario: Rates that follow each other without overlap are accepted
    Given the tax rate "Standard 2030" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 18,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2031-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Standard", "ratePercentage": 18, "startDate": "2031-01-01"}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [
        {"name": "Standard", "startDate": "2030-01-01", "endDate": "2030-12-31"},
        {"name": "Standard", "startDate": "2031-01-01"}
      ]
      """

  Scenario: Renaming a rate keeps its dates
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "name": "Reduced"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Reduced", "startDate": "2030-01-01", "endDate": null}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Reduced", "startDate": "2030-01-01"}]
      """

  Scenario: Setting an end date on a rate
    Given the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Reduced",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Reduced}}", "endDate": "2031-12-31"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Reduced", "endDate": "2031-12-31"}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Reduced", "endDate": "2031-12-31"}]
      """

  Scenario: An end date cannot come before the start date
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "endDate": "2029-12-31"}
      """
    Then the response status should be 400
    And the response error message should be "The start date must be before the end date. Choose a later end date."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "startDate": "2030-01-01", "endDate": null}]
      """

  Scenario: An end date cannot be set in the past
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "endDate": "2020-01-01"}
      """
    Then the response status should be 400
    And the response error message should be "The end date has already passed. Choose today or a later date."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "endDate": null}]
      """

  Scenario: A rate whose end date is extended cannot overlap another rate of its category
    Given the tax rate "Standard 2030" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    And the tax rate "Standard 2031" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 18,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2031-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard 2030}}", "endDate": "2031-06-30"}
      """
    Then the response status should be 400
    And the response error message should be "These dates overlap another rate."
    And Tax_Rate table should contain exactly these records:
      """json
      [
        {"name": "Standard", "startDate": "2030-01-01", "endDate": "2030-12-31"},
        {"name": "Standard", "startDate": "2031-01-01"}
      ]
      """

  Scenario: A new rate is stored under its name without extra spaces
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "  Standard   Rate ",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Standard Rate", "ratePercentage": 16}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard Rate", "startDate": "2030-01-01"}]
      """

  Scenario: A renamed rate is stored under its name without extra spaces
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "name": "  Reduced   Rate "}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Reduced Rate", "startDate": "2030-01-01"}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Reduced Rate", "startDate": "2030-01-01"}]
      """

  Scenario: A rate cannot be renamed to a blank name
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "name": ""}
      """
    Then the response status should be 400
    And the response error message should be "Enter a name for the rate."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}]
      """

  Scenario: A rate cannot be renamed to the name of another rate with no end date
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "STANDARD",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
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
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Reduced}}", "name": "standard"}
      """
    Then the response status should be 400
    And the response error message should be "That name is already in use."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}, {"name": "Reduced"}]
      """

  Scenario: A rate cannot be reopened while another rate with no end date has its name
    Given the tax rate "Reduced" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Levy",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    And the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "STANDARD",
        "name": "Levy",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Reduced}}", "endDate": null}
      """
    Then the response status should be 400
    And the response error message should be "That name is already in use."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Levy", "endDate": "2030-12-31"}, {"name": "Levy", "endDate": null}]
      """

  Scenario: An update that changes nothing is rejected
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}"}
      """
    Then the response status should be 400
    And the response error message should be "Nothing has changed. Change the name or the end date, then save again."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}]
      """

  Scenario: Updating a rate that does not exist is rejected
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "00000000-0000-0000-0000-000000000001", "name": "Reduced"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard"}]
      """

  Scenario: A line item rate without a category is recorded under Standard
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Standard", "taxCategory": "STANDARD"}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "ratePercentage": 16}]
      """

  Scenario: A line item rate can be recorded under the Reduced category
    When I POST to /secured/tax-rates with payload:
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
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Reduced", "taxCategory": "REDUCED", "ratePercentage": 8}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Reduced", "ratePercentage": 8}]
      """

  Scenario: A category that carries no tax cannot have a rate
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "ZERO_RATED",
        "name": "Levy",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "Zero-rated sales carry no tax rate. Choose Standard or Reduced."
    And Tax_Rate table should have no records in database

  Scenario: Rates of different categories cannot share a name while one has no end date
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Levy",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Levy",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "That name is already in use."
    And Tax_Rate table should have exactly 1 records in database

  Scenario: Two rates of the same category cannot overlap
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Levy",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01",
        "endDate": "2030-12-31"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "taxCategory": "REDUCED",
        "name": "Levy",
        "ratePercentage": 9,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-06-01"
      }
      """
    Then the response status should be 400
    And Tax_Rate table should have exactly 1 records in database

  Scenario: A transaction level rate belongs to no category
    Given a transaction level tax type named "Service Charge" exists
    And the tax type "Service Charge" applies in the jurisdiction "Kenya"
    And the organization has registered "Kenya - Service Charge" with payable "VAT Payable"
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - Service Charge}}",
        "name": "Service",
        "ratePercentage": 10,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "Service", "taxCategory": null}
      """
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Service", "ratePercentage": 10}]
      """

  Scenario: The only rate of a category still used by the default cannot be ended
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I PUT to /secured/tax-rates with payload:
      """json
      {"id": "{{taxRate:Standard}}", "endDate": "2031-12-31"}
      """
    Then the response status should be 400
    And the response error message should be "This rate can't be ended on that date."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "endDate": null}]
      """

  Scenario: A rate of a category still used by the default is ended by the rate that takes over
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Next",
        "ratePercentage": 18,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2032-01-01"
      }
      """
    Then the response status should be 200
    And Tax_Rate table should contain exactly these records:
      """json
      [
        {
          "name": "Standard",
          "endDate": "2031-12-31"
        },
        {
          "name": "Next",
          "endDate": null
        }
      ]
      """

  Scenario: A rate with an end date hands the rate it replaced back the day after it ends
    Given the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2030-01-01"
      }
      """
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Temporary",
        "ratePercentage": 8,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2032-01-01",
        "endDate": "2032-03-31"
      }
      """
    Then the response status should be 200
    And Tax_Rate table should contain exactly these records:
      """json
      [
        {
          "name": "Standard",
          "ratePercentage": 16,
          "startDate": "2030-01-01",
          "endDate": "2031-12-31"
        },
        {
          "name": "Temporary",
          "ratePercentage": 8,
          "startDate": "2032-01-01",
          "endDate": "2032-03-31"
        },
        {
          "name": "Standard",
          "ratePercentage": 16,
          "startDate": "2032-04-01",
          "endDate": null
        }
      ]
      """

  Scenario: A rate that takes over from an open rate cannot start in the past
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
    When I POST to /secured/tax-rates with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - VAT}}",
        "name": "Next",
        "ratePercentage": 18,
        "taxIsBilledToCustomerSeparately": false,
        "taxIsIncludedInTaxableAmount": false,
        "startDate": "2021-01-01"
      }
      """
    Then the response status should be 400
    And the response error message should be "The new rate must start later."
    And Tax_Rate table should contain exactly these records:
      """json
      [{"name": "Standard", "endDate": null}]
      """
