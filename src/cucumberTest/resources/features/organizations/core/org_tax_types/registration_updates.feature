@changes-modules @changes-organization-admins
Feature: Changing a tax type registration
  As an organization admin
  I want to change a registration's status and accounts
  So that postings follow the accounts I chose

  Background:
    Given I am authenticated as a platform admin
    And the organization user "org-user@test.local" is an organization admin
    And I am authenticated as an organization user
    And the module TAXES is active

  Scenario: Changing a registration's status to inactive keeps the registration
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "status": "INACTIVE"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"taxLabel": "Kenya - VAT", "status": "INACTIVE"}
      """
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"status": "INACTIVE", "recoverableAccountCode": "001.001.004.001"}
      """

  Scenario: Changing a registration's payable account moves it to the new account
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    And a payable tax account named "VAT Interest Payable" exists
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "payableAccountCode": "{{taxAccount:VAT Interest Payable}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"taxLabel": "Kenya - VAT", "payableAccountCode": "002.002.002", "payableAccount": "VAT Interest Payable (2.2.2)"}
      """
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"payableAccountCode": "002.002.002"}
      """

  Scenario: Clearing the recoverable account of a recoverable tax type is rejected
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:Kenya - VAT}}", "recoverableAccountCode": ""}
      """
    Then the response status should be 400
    And the response error message should be "Kenya - VAT requires a recoverable account"
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"recoverableAccountCode": "001.001.004.001"}
      """

  Scenario: Updating a non-recoverable registration drops the recoverable account it is given
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "UK" exists
    And a non-recoverable tax type named "Levy" exists
    And the tax type "Levy" applies in the jurisdiction "UK"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "UK - Levy" with payable "VAT Payable"
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "{{orgTaxType:UK - Levy}}", "recoverableAccountCode": "{{taxAccount:VAT Recoverable}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"taxLabel": "UK - Levy", "payableAccount": "VAT Payable (2.2.1)", "recoverableAccount": null}
      """
    And Org_Jurisdiction_Tax_Type should match example:
      """json
      {"recoverableAccountCode": null}
      """

  Scenario: Updating a registration that does not exist is rejected
    Given a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a tax type named "VAT" exists
    And the tax type "VAT" applies in the jurisdiction "Kenya"
    And a payable tax account named "VAT Payable" exists
    And a recoverable tax account named "VAT Recoverable" exists
    And the organization has registered "Kenya - VAT" with payable "VAT Payable" and recoverable "VAT Recoverable"
    When I PUT to /secured/org-tax-types with payload:
      """json
      {"id": "00000000-0000-0000-0000-000000000001", "status": "INACTIVE"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And Org_Jurisdiction_Tax_Type table should contain exactly these records:
      """json
      [{"status": "ACTIVE"}]
      """
