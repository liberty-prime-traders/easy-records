@changes-modules @changes-organization-admins
Feature: Accounts behind a tax type registration
  As an organization admin
  I want a registration to be refused when its accounts do not fit its recovery type
  So that tax postings land on the right kind of account

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: A payable account must exist
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "999.999",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Payable tax account not found: 999.999"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A payable account must be a liability
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Recoverable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Org-defined payable tax account must be of type Liability"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: The system Tax Payable account cannot be used as a payable account
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "002.002",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Payable tax account must be under the TAX_PAYABLE parent account"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A recoverable tax type requires a recoverable account
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": null
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Kenya - VAT requires a recoverable account"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A recoverable account must be an asset
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Payable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Org-defined recoverable tax account must be of type Asset"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A payable account is required
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a recoverable tax account named "VAT Recoverable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Every tax type must be associated with a payable account"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A non-recoverable tax type rejects a recoverable account, so a batch saves nothing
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
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "UK - Levy is not recoverable, so a recoverable account should not be provided"
    And Org_Jurisdiction_Tax_Type table should have no records in database
