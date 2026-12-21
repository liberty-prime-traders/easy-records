@changes-modules @changes-organization-admins
Feature: Refused tax type registrations
  As an organization admin
  I want a registration that repeats or points at nothing to be refused
  So that each jurisdiction tax type is registered once and only while it applies

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: The same jurisdiction tax type cannot appear twice in one request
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
        },
        {
          "jurisdictionTaxTypeId": "{{jurisdictionTaxType:Kenya - VAT}}",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}",
          "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Duplicate jurisdiction tax type in request: Kenya - VAT"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A jurisdiction tax type already registered cannot be registered again
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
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
    Then the response status should be 400
    And the response error message should be "Kenya - VAT is already registered for this organization"
    And Org_Jurisdiction_Tax_Type table should contain exactly these records:
      """json
      [{"payableAccountCode": "002.002.001", "recoverableAccountCode": "001.001.004.001"}]
      """

  Scenario: A jurisdiction tax type that does not exist is rejected
    Given a payable tax account named "VAT Payable" exists
    When I POST to /secured/org-tax-types with payload:
      """json
      [
        {
          "jurisdictionTaxTypeId": "00000000-0000-0000-0000-000000000001",
          "defaultTaxCategory": "STANDARD",
          "payableAccountCode": "{{taxAccount:VAT Payable}}"
        }
      ]
      """
    Then the response status should be 400
    And the response error message should be "Jurisdiction tax type not found: 00000000-0000-0000-0000-000000000001"
    And Org_Jurisdiction_Tax_Type table should have no records in database

  Scenario: A jurisdiction tax type stopped on its jurisdiction cannot be registered
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And the tax type "VAT" is stopped in the jurisdiction "Kenya"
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
    Then the response status should be 400
    And the response error message should be "Jurisdiction tax type not found or is already stopped: Kenya - VAT"
    And Org_Jurisdiction_Tax_Type table should have no records in database
