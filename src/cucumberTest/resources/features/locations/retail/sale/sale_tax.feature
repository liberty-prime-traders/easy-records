@changes-modules
@consumes-from-kafka
Feature: Tax on a sale
  As an accountant
  I want a confirmed sale to charge the tax in force and book it to the tax account
  So that what the customer owes includes the tax and a void takes the tax back out

  Background:
    Given I am authenticated as a platform admin
    And the module TAXES is active
    And a jurisdiction type named "Country" exists
    And a jurisdiction named "Kenya" exists
    And a transaction level tax type named "TOT" exists
    And the tax type "TOT" applies in the jurisdiction "Kenya"
    And the tax type "TOT" has a SALE trigger paid by the payer
    And sale prices are entered excluding tax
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
    And the location product named "Milk" should have "12" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed

  Scenario: A 16 percent tax billed on top is added to what the customer owes and credited to the tax account
    Then the ledger entries for "{{saleReference}}" should be exactly:
      | account                    | name               | type   | amount |
      | 001.001.002.001            | Trade Receivables  | debit  | 34.80  |
      | 004.001.001                | Gross Sales        | credit | 30.00  |
      | {{taxAccount:TOT Payable}} | TOT Payable        | credit | 4.80   |
      | 005.001.001                | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003                | Inventory          | credit | 12.00  |
    And the subledger entries for "{{saleReference}}" should be exactly:
      | contact                            | payable | receivable | running payable | running receivable |
      | {{customerReference:Mara Traders}} | 0.00    | 34.80      | 0.00            | 34.80              |
    And Tax_Entry table should contain exactly these records:
      """json
      [{"sourceReferenceNumber": "{{saleReference}}", "sourceType": "SALE", "taxAmount": 4.80}]
      """
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{customerReference:Mara Traders}}",
        "receivableBalance": 34.80,
        "netBalance": 34.80
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"}
      ]
      """

  Scenario: Voiding the sale takes the tax back out of the tax account
    Given the ledger group for "{{saleReference}}" should have source type "SALE"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    Then the response status should be 200
    And the Redis sale session {{saleSessionId}} is not stored
    Then the ledger entries of source type "SALE_VOID" for "{{saleReference}}" should be exactly:
      | account                    | name               | type   | amount |
      | 001.001.002.001            | Trade Receivables  | credit | 34.80  |
      | 004.001.001                | Gross Sales        | debit  | 30.00  |
      | {{taxAccount:TOT Payable}} | TOT Payable        | debit  | 4.80   |
      | 001.001.003                | Inventory          | debit  | 12.00  |
      | 005.001.001                | Cost of Goods Sold | credit | 12.00  |
    And Tax_Entry table should have exactly 2 records in database
    And the account balances should be:
      | account         | name             | balance |
      | 001.001.003     | Inventory        | 48.00   |
      | 001.001         | Current Assets   | 48.00   |
      | 001             | Assets           | 48.00   |
      | 002.001.001     | Trade Payables   | 48.00   |
      | 002.001         | Accounts Payable | 48.00   |
      | 002             | Liabilities      | 48.00   |
    And no other account should have a balance
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "SALE_VOIDED", "outcome": "SUCCEEDED", "details": {"reason": "Customer cancelled"}}
      ]
      """
