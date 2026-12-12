@changes-modules
@consumes-from-kafka
Feature: Tax treatment on a sale
  As an accountant
  I want a sale to read prices as including or excluding tax and to tell who bears the tax
  So that each tax entry keeps the answers it was calculated with

  Background:
    Given I am authenticated as a platform admin
    And the module TAXES is active
    And a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a transaction level tax type named "TOT" exists
    And the tax type "TOT" applies in the jurisdiction "Kenya"
    And a payable tax account named "TOT Payable" exists
    And the organization has registered "Kenya - TOT" with payable "TOT Payable"
    And the tax rate "Standard" is created with payload:
      """json
      {
        "orgJurisdictionTaxTypeId": "{{orgTaxType:Kenya - TOT}}",
        "name": "Standard",
        "ratePercentage": 16,
        "startDate": "{{today}}"
      }
      """
    And I am authenticated as an organization user
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |

  Scenario: Prices that include tax carry the tax inside what the customer pays
    Given I am authenticated as a platform admin
    And the tax type "TOT" has a SALE trigger paid by the payer
    And sale prices are entered including tax
    And I am authenticated as an organization user
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    When the sale session is confirmed
    Then Tax_Entry should match example:
      """json
      [
        {
          "sourceType": "SALE",
          "paidBy": "PAYER",
          "priceBasis": "INCLUDES_TAX",
          "taxableAmount": 30.00,
          "resolvedTaxableBase": 25.86,
          "taxAmount": 4.14
        }
      ]
      """
    And the subledger entries for "{{saleReference}}" should be exactly:
      | contact                            | payable | receivable | running payable | running receivable |
      | {{customerReference:Mara Traders}} | 0.00    | 30.00      | 0.00            | 30.00              |

  Scenario: A tax the business pays itself is not added to what the customer pays
    Given I am authenticated as a platform admin
    And the tax type "TOT" has a SALE trigger paid by the business
    And I am authenticated as an organization user
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    When the sale session is confirmed
    Then Tax_Entry should match example:
      """json
      [
        {
          "sourceType": "SALE",
          "paidBy": "BUSINESS",
          "priceBasis": null,
          "taxableAmount": 30.00,
          "resolvedTaxableBase": 30.00,
          "taxAmount": 4.80
        }
      ]
      """
    And the subledger entries for "{{saleReference}}" should be exactly:
      | contact                            | payable | receivable | running payable | running receivable |
      | {{customerReference:Mara Traders}} | 0.00    | 30.00      | 0.00            | 30.00              |
