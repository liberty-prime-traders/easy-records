@consumes-from-kafka
Feature: Voiding a sale
  As a manager
  I want to void a sale made by mistake
  So that the stock goes back on the shelf and the books and the customer's balance return to where they were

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
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And the ledger group for "{{saleReference}}" should have source type "SALE"
    And the location product named "Milk" should have "9" on hand

  Scenario: Voiding a sale on credit puts the stock back and reverses the revenue, the cost and what the customer owed
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "VOIDED", "referenceNumber": "{{saleReference}}"}
      """
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "VOIDED"}
      """
    And the location product named "Milk" should have "12" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 12.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 12.00  |
    And the Redis sale session {{saleSessionId}} is not stored
    And the subledger entries of source type "SALE_VOID" for "{{saleReference}}" should be exactly:
      | contact                            | payable | receivable | running payable | running receivable |
      | {{customerReference:Mara Traders}} | 30.00   | 0.00       | 30.00           | 30.00              |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 48.00   |
      | 001.001         | Current Assets     | 48.00   |
      | 001             | Assets             | 48.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
    And LedgerEntryGroup table should have exactly 3 records in database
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
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled"}
        }
      ]
      """

  Scenario: A sale that has been paid cannot be voided until its payment is voided
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    Then the response status should be 400
    And the response error message should be "Cannot void a sale with active payments"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "CONFIRMED"}
      """
    And the location product named "Milk" should have "9" on hand
    And SalePaymentVoid table should have exactly 0 records in database
    And no "SALE_VOID" ledger group should exist
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "originalStatus": "CONFIRMED",
        "salePayments": [
          {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00, "voidedReason": null}
        ],
        "totals": {
          "receivableTotal": 30.00,
          "paymentTotal": 10.00,
          "balance": 20.00
        }
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED", "details": {"paymentMethod": "Till", "amount": "KES 10.00"}},
        {
          "action": "SALE_VOIDED",
          "outcome": "FAILED",
          "saleId": "{{saleId}}",
          "failureCode": "SAL06",
          "failureMessage": "Cannot void a sale with active payments"
        }
      ]
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    Then the response status should be 200
    And SalePaymentVoid table should have exactly 1 records in database
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [
          {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00, "voidedReason": "Wrong tender"}
        ],
        "totals": {
          "receivableTotal": 30.00,
          "paymentTotal": 0.00,
          "balance": 30.00
        }
      }
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "VOIDED", "referenceNumber": "{{saleReference}}"}
      """
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "VOIDED"}
      """
    And the location product named "Milk" should have "12" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 12.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 12.00  |
    And the account balances should be:
      | account         | name               | balance |
      | 001.001.003     | Inventory          | 48.00   |
      | 001.001         | Current Assets     | 48.00   |
      | 001             | Assets             | 48.00   |
      | 002.001.001     | Trade Payables     | 48.00   |
      | 002.001         | Accounts Payable   | 48.00   |
      | 002             | Liabilities        | 48.00   |
    And no other account should have a balance
    And the Redis sale session {{saleSessionId}} is not stored
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED", "details": {"paymentMethod": "Till", "amount": "KES 10.00"}},
        {
          "action": "SALE_VOIDED",
          "outcome": "FAILED",
          "saleId": "{{saleId}}",
          "failureCode": "SAL06",
          "failureMessage": "Cannot void a sale with active payments"
        },
        {"action": "PAYMENT_VOIDED", "outcome": "SUCCEEDED", "details": {"paymentMethod": "Till", "amount": "KES 10.00"}},
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled"}
        }
      ]
      """

  Scenario: A sale cannot be voided twice
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Again"}
      """
    Then the response status should be 400
    And the response error message should be "Sale {{saleReference}} is already voided"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "VOIDED"}
      """
    And LedgerEntryGroup table should have exactly 3 records in database
    And the location product named "Milk" should have "12" on hand
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled"}
        },
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "SALE_VOIDED",
          "outcome": "FAILED",
          "sessionId": "{{saleSessionId}}",
          "saleId": "{{saleId}}",
          "failureCode": "SAL04",
          "failureMessage": "Sale {{saleReference}} is already voided"
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "originalStatus": "VOIDED",
        "saleLines": [{"locationProductId": "{{locationProductId:Milk}}"}]
      }
      """
