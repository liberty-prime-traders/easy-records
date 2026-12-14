@consumes-from-kafka
Feature: Confirming a sale
  As a cashier
  I want a confirmed sale to take stock out, book the revenue and cost and show what the customer still owes
  So that the shelves, the books and the customer's balance agree

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a payment method named "Till" exists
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
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"

  Scenario: A sale paid in full at the till books revenue and cost, takes the stock out and leaves nothing owed
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 30.00}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "CONFIRMED",
        "paymentStatus": "FULLY_SETTLED",
        "totals": {"subtotal": 30.00, "paymentTotal": 30.00, "receivableTotal": 30.00, "balance": 0}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "CONFIRMED", "paymentStatus": "FULLY_SETTLED"}
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And the location product named "Milk" should have "9" on hand
    And the ledger group for "{{saleReference}}" should have source type "SALE"
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name                | type   | amount |
      | 001.001.002.001 | Trade Receivables   | debit  | 30.00  |
      | 004.001.001     | Gross Sales         | credit | 30.00  |
      | 005.001.001     | Cost of Goods Sold  | debit  | 12.00  |
      | 001.001.003     | Inventory           | credit | 12.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.001     | Cash               | 30.00   |
      | 001.001.002.001 | Trade Receivables  | 0.00    |
      | 001.001.003     | Inventory          | 36.00   |
      | 001.001         | Current Assets     | 66.00   |
      | 001             | Assets             | 66.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
      | 004.001.001     | Gross Sales        | 30.00   |
      | 004.001         | Sales Revenue      | 30.00   |
      | 004             | Revenue            | 30.00   |
      | 005.001.001     | Cost of Goods Sold | 12.00   |
      | 005.001         | Cost of Goods      | 12.00   |
      | 005             | Expenses           | 12.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    # The sale and its payment post independently, so the running figures of one row depend on which lands first.
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{customerReference:Mara Traders}}",
        "receivableBalance": 30,
        "payableBalance": 30,
        "netBalance": 0
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 30.00"}
        },
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"}
      ]
      """

  Scenario: A sale confirmed with nothing paid leaves the whole amount owed by the customer
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "CONFIRMED",
        "paymentStatus": "UNPAID",
        "totals": {"subtotal": 30.00, "paymentTotal": 0, "receivableTotal": 30.00, "balance": 30.00}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "CONFIRMED", "paymentStatus": "UNPAID"}
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And the location product named "Milk" should have "9" on hand
    And the ledger entries for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | debit  | 30.00  |
      | 004.001.001     | Gross Sales        | credit | 30.00  |
      | 005.001.001     | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003     | Inventory          | credit | 12.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.002.001 | Trade Receivables  | 30.00   |
      | 001.001.003     | Inventory          | 36.00   |
      | 001.001.002     | Accounts Receivable | 30.00  |
      | 001.001         | Current Assets     | 66.00   |
      | 001             | Assets             | 66.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
      | 004.001.001     | Gross Sales        | 30.00   |
      | 004.001         | Sales Revenue      | 30.00   |
      | 004             | Revenue            | 30.00   |
      | 005.001.001     | Cost of Goods Sold | 12.00   |
      | 005.001         | Cost of Goods      | 12.00   |
      | 005             | Expenses           | 12.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{customerReference:Mara Traders}}",
        "receivableBalance": 30,
        "payableBalance": 0,
        "netBalance": 30
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"}
      ]
      """

  Scenario: Selling more than is on the shelf is refused and nothing is written
    Given I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 13, "unitId": "{{unitValue}}"}
        ]
      }
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 400
    And the response error should contain "Milk. Available: 12 Pieces, Requested: 13 Pieces"
    And Sale table should have exactly 0 records in database
    And LedgerEntryGroup table should have exactly 1 records in database
    And the location product named "Milk" should have "12" on hand
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": null,
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 13,
            "lineTotal": 130.00
          }
        ]
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "SALE_CONFIRMED", "outcome": "FAILED", "saleId": null, "failureCode": "SAL08"}
      ]
      """
