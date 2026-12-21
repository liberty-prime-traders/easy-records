@changes-modules @changes-organization-admins
Feature: Registering organization tax types
  As an organization admin
  I want to register the jurisdiction tax types my organization charges and recovers
  So that each registration points at accounts that match its recovery type

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: An organization starts with no tax types registered
    When I GET from /secured/org-tax-types
    Then the response status should be 200
    And response list size is 0

  Scenario: Available lists a jurisdiction tax type the organization has not registered
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    When I GET from /secured/org-tax-types/available
    Then the response status should be 200
    And response contains details:
      """json
      [{"label": "Kenya", "children": [{"label": "Kenya - VAT", "selectable": true}]}]
      """

  Scenario: Registering a jurisdiction tax type removes it from available
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I GET from /secured/org-tax-types/available
    Then the response status should be 200
    And response list size is 0
    And Org_Jurisdiction_Tax_Type table should contain exactly these records:
      """json
      [{"payableAccountCode": "002.002.001", "recoverableAccountCode": "001.001.004.001"}]
      """

  Scenario: Creating a tax type stores it and shows its account names
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "taxLabel": "Kenya - VAT",
          "payableAccount": "VAT Payable (2.2.1)",
          "recoverableAccount": "VAT Recoverable (1.1.4.1)"
        }
      ]
      """
    When I GET from /secured/org-tax-types
    Then response list size is 1
    And response contains details:
      """json
      [
        {
          "taxLabel": "Kenya - VAT",
          "payableAccount": "VAT Payable (2.2.1)",
          "recoverableAccount": "VAT Recoverable (1.1.4.1)"
        }
      ]
      """
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"payableAccountCode": "002.002.001", "recoverableAccountCode": "001.001.004.001"}
      """

  Scenario: A non-recoverable tax type is registered with only a payable account
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "UK" exists
    And a non-recoverable tax type named "Levy" exists
    And the tax type "Levy" applies in the jurisdiction "UK"
    And a payable tax account named "VAT Payable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:UK - Levy}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}"
        }
      ]
      """
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "taxLabel": "UK - Levy",
          "taxRecoveryType": "NON_RECOVERABLE",
          "payableAccount": "VAT Payable (2.2.1)",
          "recoverableAccount": null
        }
      ]
      """
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"payableAccountCode": "002.002.001", "recoverableAccountCode": null}
      """

  Scenario: Several jurisdiction tax types are registered in one request
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a jurisdiction named "UK" exists
    And a tax type named "VAT" exists
    And a non-recoverable tax type named "Levy" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And the tax type "Levy" applies in the jurisdiction "UK"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        },
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:UK - Levy}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}"
        }
      ]
      """
    Then the response status should be 200
    And response list size is 2
    And response contains details:
      """json
      [
        {
          "taxLabel": "Kenya - VAT",
          "payableAccount": "VAT Payable (2.2.1)",
          "recoverableAccount": "VAT Recoverable (1.1.4.1)"
        },
        {"taxLabel": "UK - Levy", "payableAccount": "VAT Payable (2.2.1)", "recoverableAccount": null}
      ]
      """
    And Org_Jurisdiction_Tax_Type table should contain exactly these records:
      """json
      [
        {"payableAccountCode": "002.002.001", "recoverableAccountCode": "001.001.004.001"},
        {"payableAccountCode": "002.002.001", "recoverableAccountCode": null}
      ]
      """
