@consumes-from-kafka
Feature: Tax when a taxed confirmed sale is combined
  As an accountant
  I want combining a taxed sale to take its tax back out once and the combined sale to be taxed when it is confirmed
  So that the tax account never counts the same sale twice

  Background:
    Given I am authenticated as a platform admin
    And the platform admin is an organization admin
    And tax configuration is active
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
        "taxIsBilledToCustomerSeparately": true,
        "taxIsIncludedInTaxableAmount": false,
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
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And the ledger group for "{{saleReference->0}}" should have source type "SALE"

  Scenario: Combining a taxed sale reverses its tax once and posts nothing for the combined draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DRAFT", "totals": {"subtotal": 70.00}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "VOIDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "taxTotal": 4.8,
          "taxBilled": 4.8
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleVoid table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "reason": "Consolidated into {{consolidatedReference}}"}
      ]
      """
    And Tax_Entry table should contain exactly these records:
      """json
      [
        {
          "sourceReferenceNumber": "{{saleReference->0}}",
          "sourceType": "SALE",
          "direction": "OUTPUT",
          "rate": 16,
          "taxableAmount": 30.0,
          "taxAmount": 4.8
        },
        {
          "sourceReferenceNumber": "{{saleReference->0}}",
          "sourceType": "SALE_VOID",
          "direction": "OUTPUT",
          "rate": 16,
          "taxableAmount": -30.0,
          "taxAmount": -4.8
        }
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->0}}" should be exactly:
      | account                    | name               | type   | amount |
      | 001.001.002.001            | Trade Receivables  | credit | 34.80  |
      | 004.001.001                | Gross Sales        | debit  | 30.00  |
      | {{taxAccount:TOT Payable}} | TOT Payable        | debit  | 4.80   |
      | 001.001.003                | Inventory          | debit  | 12.00  |
      | 005.001.001                | Cost of Goods Sold | credit | 12.00  |
    And exactly 1 "SALE_VOID" ledger group should have been posted
    And exactly 1 "SALE" ledger group should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Confirming the combined draft taxes the combined goods once
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "saleSessionId"
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "referenceNumber" as "combinedReference"
    And the ledger entries for "{{combinedReference}}" should be exactly:
      | account                    | name               | type   | amount |
      | 001.001.002.001            | Trade Receivables  | debit  | 81.20  |
      | 004.001.001                | Gross Sales        | credit | 70.00  |
      | {{taxAccount:TOT Payable}} | TOT Payable        | credit | 11.20  |
      | 005.001.001                | Cost of Goods Sold | debit  | 28.00  |
      | 001.001.003                | Inventory          | credit | 28.00  |
    And Tax_Entry table should contain exactly these records:
      """json
      [
        {
          "sourceReferenceNumber": "{{saleReference->0}}",
          "sourceType": "SALE",
          "taxAmount": 4.8
        },
        {
          "sourceReferenceNumber": "{{saleReference->0}}",
          "sourceType": "SALE_VOID",
          "taxAmount": -4.8
        },
        {
          "sourceReferenceNumber": "{{combinedReference}}",
          "sourceType": "SALE",
          "direction": "OUTPUT",
          "rate": 16,
          "taxableAmount": 70.0,
          "taxAmount": 11.2
        }
      ]
      """
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "VOIDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "taxTotal": 4.8
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{combinedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "CONFIRMED",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "taxTotal": 11.2,
          "taxBilled": 11.2
        }
      ]
      """
    And the location product named "Milk" should have "5" on hand
    And exactly 1 "SALE_VOID" ledger group should have been posted
    And exactly 2 "SALE" ledger groups should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """
