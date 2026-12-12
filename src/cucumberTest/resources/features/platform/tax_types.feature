Feature: Tax types
  As a platform admin
  I want to define the taxes the platform can apply
  So that every tax has a unique name and a clear recovery and application level

  Background:
    Given I am authenticated as a platform admin

  Scenario: Creating a tax type stores it with its settings and lists it
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "GST",
        "description": "Goods and services tax",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "name": "GST",
        "description": "Goods and services tax",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """
    When I GET from /secured/tax-types
    Then response contains details:
      """json
      [
        {
          "name": "GST",
          "description": "Goods and services tax",
          "calculationMethod": "PERCENTAGE",
          "taxRecoveryType": "RECOVERABLE",
          "taxApplicationLevel": "LINE_ITEM",
          "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
        }
      ]
      """
    And Tax_Type should match example:
      """json
      {
        "name": "GST",
        "description": "Goods and services tax",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """

  Scenario: A tax type needs a name
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "   ",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """
    Then the response status should be 400
    And the response error message should be "Name must not be blank"
    And Tax_Type table should have no records in database

  Scenario: A tax type needs at least one tax category
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "GST",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": []
      }
      """
    Then the response status should be 400
    And the response error message should be "At least one tax category is required"
    And Tax_Type table should have no records in database

  Scenario: A transaction level tax type is stored with no tax categories
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "TOT",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "NON_RECOVERABLE",
        "taxApplicationLevel": "TRANSACTION"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "TOT", "taxApplicationLevel": "TRANSACTION", "supportedTaxCategories": []}
      """
    And Tax_Type should match example:
      """json
      {"name": "TOT", "taxApplicationLevel": "TRANSACTION", "supportedTaxCategories": []}
      """

  Scenario: Moving an unused tax type to the transaction level empties its tax categories
    Given a tax type named "GST" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:GST}}", "taxApplicationLevel": "TRANSACTION"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "GST", "taxApplicationLevel": "TRANSACTION", "supportedTaxCategories": []}
      """
    And Tax_Type should match example:
      """json
      {"name": "GST", "taxApplicationLevel": "TRANSACTION", "supportedTaxCategories": []}
      """

  Scenario: A transaction level tax type moves to the line level together with its tax categories
    Given a transaction level tax type named "Service Charge" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {
        "id": "{{taxType:Service Charge}}",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "EXEMPT"]
      }
      """
    Then the response status should be 200
    And Tax_Type should match example:
      """json
      {
        "name": "Service Charge",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "EXEMPT"]
      }
      """

  Scenario Outline: Tax type names are unique ignoring case and spacing
    Given a tax type named "GST" exists
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "<name>",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """
    Then the response status should be 400
    And the response error message should be "A tax type named '<name>' already exists"
    And Tax_Type table should contain exactly these records:
      """json
      [{"name": "GST"}]
      """

    Examples:
      | name  |
      | gst   |
      | G S T |

  Scenario: Renaming a tax type frees its old name
    Given a tax type named "GST" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:GST}}", "name": "VAT"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"name": "VAT"}
      """
    When I POST to /secured/tax-types with payload:
      """json
      {
        "name": "GST",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """
    Then the response status should be 200
    And Tax_Type table should contain exactly these records:
      """json
      [{"name": "VAT"}, {"name": "GST"}]
      """

  Scenario: A partial edit that only carries a description keeps the other settings
    Given a tax type named "GST" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:GST}}", "description": "Goods and services tax"}
      """
    Then the response status should be 200
    And Tax_Type should match example:
      """json
      {
        "name": "GST",
        "description": "Goods and services tax",
        "calculationMethod": "PERCENTAGE",
        "taxRecoveryType": "RECOVERABLE",
        "taxApplicationLevel": "LINE_ITEM",
        "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]
      }
      """

  Scenario: An update cannot remove every tax category from a tax type
    Given a tax type named "GST" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:GST}}", "supportedTaxCategories": []}
      """
    Then the response status should be 400
    And the response error message should be "At least one tax category is required"
    And Tax_Type should match example:
      """json
      {"name": "GST", "supportedTaxCategories": ["STANDARD", "REDUCED", "ZERO_RATED", "EXEMPT"]}
      """

  Scenario: A tax category nobody uses can be removed from a tax type
    Given a tax type named "GST" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:GST}}", "supportedTaxCategories": ["STANDARD", "REDUCED"]}
      """
    Then the response status should be 200
    And Tax_Type should match example:
      """json
      {"name": "GST", "supportedTaxCategories": ["STANDARD", "REDUCED"]}
      """

  Scenario: A tax type cannot be renamed to another tax type's name
    Given a tax type named "GST" exists
    And a tax type named "VAT" exists
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "{{taxType:VAT}}", "name": "gst"}
      """
    Then the response status should be 400
    And the response error message should be "A tax type named 'gst' already exists"
    And Tax_Type table should contain exactly these records:
      """json
      [{"name": "VAT"}, {"name": "GST"}]
      """

  Scenario: Updating a tax type that does not exist is rejected
    When I PUT to /secured/tax-types with payload:
      """json
      {"id": "00000000-0000-0000-0000-000000000001", "name": "Ghost"}
      """
    Then the response status should be 400
    And the response error message should be "Attempted to Update non-existent record"
    And Tax_Type table should have no records in database

  Scenario: Deleting an unused tax type removes it
    Given a tax type named "GST" exists
    When I DELETE to /secured/tax-types/{{taxType:GST}}
    Then the response status should be 204
    And Tax_Type table should have no records in database

  Scenario: A tax type linked to a jurisdiction cannot be deleted
    Given a jurisdiction type named "Country" exists
    And a tax type named "GST" exists
    And I POST to /secured/jurisdictions with payload:
      """json
      {
        "name": "Kenya",
        "jurisdictionTypeId": "{{jurisdictionType:Country}}",
        "taxTypesToAddOrReactivate": ["{{taxType:GST}}"]
      }
      """
    And I remember the response field "id" as "jurisdiction"
    When I DELETE to /secured/tax-types/{{taxType:GST}}
    Then the response status should be 400
    And the response error message should be "Tax type is in use and cannot be deleted"
    And Tax_Type should match example:
      """json
      {"name": "GST"}
      """
    When I PUT to /secured/jurisdictions with payload:
      """json
      {"id": "{{jurisdiction}}", "taxTypesToDiscontinue": ["{{taxType:GST}}"]}
      """
    Then the response status should be 200
    When I DELETE to /secured/tax-types/{{taxType:GST}}
    Then the response status should be 400
    And the response error message should be "Tax type is in use and cannot be deleted"
    And Tax_Type should match example:
      """json
      {"name": "GST"}
      """
