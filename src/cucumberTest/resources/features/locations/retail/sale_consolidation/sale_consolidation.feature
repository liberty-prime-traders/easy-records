@consumes-from-kafka
Feature: Combining several sales of one customer into one
  As a cashier
  I want to fold a customer's sales into a single sale
  So that the customer gets one document while the old sales are voided and the stock and the books stay right

  Background:
    Given a category named "Grocery" exists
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
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And the ledger group for "{{saleReference->0}}" should have source type "SALE"
    And the ledger group for "{{saleReference->1}}" should have source type "SALE"
    And the location product named "Milk" should have "5" on hand

  Scenario: Two confirmed sales become one draft with the lines added up and the old sales voided
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "contactLabel": "Mara Traders",
        "saleLines": [{"quantity": 7, "unitPrice": 10.00, "lineTotal": 70.00}],
        "totals": {"subtotal": 70.00, "receivableTotal": 70.00}
      }
      """
    And Sale should exist in database with id {{saleId->0}} and options:
      """json
      {"status": "VOIDED"}
      """
    And Sale should exist in database with id {{saleId->1}} and options:
      """json
      {"status": "VOIDED"}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And Sale activity should match example:
      """json
      {
        "action": "CONSOLIDATION_GENERATED",
        "outcome": "SUCCEEDED",
        "saleId": "{{saleId->2}}",
        "details": {"consolidatedSales": "{{saleReference->0}}, {{saleReference->1}}"}
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "CONSOLIDATION_STARTED",
        "outcome": "SUCCEEDED",
        "saleId": "{{saleId->0}}",
        "details": {"consolidating": "{{saleReference->0}}, {{saleReference->1}}"}
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "LINE_CONSOLIDATED",
        "saleId": "{{saleId->0}}",
        "details": {
          "product": "{{locationProductReference:Milk}} - Milk",
          "quantity": "3 Pieces",
          "movedTo": "{{saleReference->2}}",
          "combinedWith": "4 Pieces from {{saleReference->1}}",
          "total": "7 Pieces"
        }
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "LINE_CONSOLIDATED",
        "saleId": "{{saleId->2}}",
        "details": {
          "product": "{{locationProductReference:Milk}} - Milk",
          "distribution": "3 Pieces ({{saleReference->0}}) + 4 Pieces ({{saleReference->1}}) = 7 Pieces"
        }
      }
      """
    And I remember the response field "id" as "saleSessionId"
    When I GET from /secured/sale-sessions/{{saleSessionId}}/activity
    Then the response status should be 200
    And response contains no item with details:
      """json
      {"details": [{"key": "movedTo", "value": "{{saleReference->2}}"}]}
      """
    And response contains item with details:
      """json
      {
        "action": "LINE_CONSOLIDATED",
        "details": [
          {"key": "product", "value": "{{locationProductReference:Milk}} - Milk", "layout": "INLINE"},
          {
            "key": "distribution",
            "value": "3 Pieces ({{saleReference->0}}) + 4 Pieces ({{saleReference->1}}) = 7 Pieces",
            "layout": "BLOCK"
          }
        ]
      }
      """
    And Sale table should have exactly 3 records in database
    And the location product named "Milk" should have "12" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->0}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 12.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 12.00  |
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->1}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 40.00  |
      | 004.001.001     | Gross Sales        | debit  | 40.00  |
      | 001.001.003     | Inventory          | debit  | 16.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 16.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 48.00   |
      | 001.001         | Current Assets     | 48.00   |
      | 001             | Assets             | 48.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
    And no other account should have a balance
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Confirming the combined sale takes the stock out once and owes the customer the sum
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "saleSessionId"
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "CONFIRMED", "totals": {"subtotal": 70.00, "receivableTotal": 70.00}}
      """
    And I remember the response field "referenceNumber" as "saleReference"
    And the location product named "Milk" should have "5" on hand
    And the ledger entries for "{{saleReference->2}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 70.00  |
      | 004.001.001     | Gross Sales        | credit | 70.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 28.00  |
      | 001.001.003     | Inventory          | credit | 28.00  |
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.002.001 | Trade Receivables   | 70.00   |
      | 001.001.002     | Accounts Receivable | 70.00   |
      | 001.001.003     | Inventory           | 20.00   |
      | 001.001         | Current Assets      | 90.00   |
      | 001             | Assets              | 90.00   |
      | 002.001.001     | Trade Payables      | 48.00   |
      | 002.001         | Accounts Payable    | 48.00   |
      | 002             | Liabilities         | 48.00   |
      | 004.001.001     | Gross Sales         | 70.00   |
      | 004.001         | Sales Revenue       | 70.00   |
      | 004             | Revenue             | 70.00   |
      | 005.001.001     | Cost of Goods Sold  | 28.00   |
      | 005.001         | Cost of Goods       | 28.00   |
      | 005             | Expenses            | 28.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{customerReference:Mara Traders}}",
        "receivableBalance": 140,
        "payableBalance": 70,
        "netBalance": 70
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Sales of different customers cannot be combined and nothing is voided
    Given a sale customer named "Zed Stores" exists
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Zed Stores}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 1}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->2}}"]}
      """
    Then the response status should be 400
    And the response error message should be "Sales for different customers cannot be consolidated"
    And Sale table should have exactly 3 records in database
    And Sale should exist in database with id {{saleId->0}} and options:
      """json
      {"status": "CONFIRMED"}
      """
    And Sale should exist in database with id {{saleId->1}} and options:
      """json
      {"status": "CONFIRMED"}
      """
    And Sale should exist in database with id {{saleId->2}} and options:
      """json
      {"status": "CONFIRMED"}
      """
    And the location product named "Milk" should have "4" on hand
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {
          "action": "CONSOLIDATION_STARTED",
          "outcome": "FAILED",
          "saleId": "{{saleId->0}}",
          "failureCode": "CON02",
          "failureMessage": "Sales for different customers cannot be consolidated"
        },
        {
          "action": "CONSOLIDATION_STARTED",
          "outcome": "FAILED",
          "saleId": "{{saleId->2}}",
          "failureCode": "CON02",
          "failureMessage": "Sales for different customers cannot be consolidated"
        }
      ]
      """
