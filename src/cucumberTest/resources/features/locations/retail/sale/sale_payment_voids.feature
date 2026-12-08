@consumes-from-kafka
Feature: Voiding a payment on a sale
  As a cashier
  I want to void a payment taken by mistake
  So that the sale owes what it did before and the till and the customer's balance go back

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
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 10.00   |
      | 001.001.002.001 | Trade Receivables | 20.00   |

  Scenario: Voiding a payment marks it voided, reopens the balance and puts the cash and the receivable back
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"salePayments": [{"paymentMethod": "Till", "amount": 10.00, "voidedReason": "Wrong tender"}]}
      """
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
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"paymentStatus": "UNPAID"}
      """
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 0.00    |
      | 001.001.002.001 | Trade Receivables | 30.00   |
    And LedgerEntryGroup table should have exactly 4 records in database
    When I GET from /secured/contacts
    Then response contains item with details:
      """json
      {
        "referenceNumber": "{{customerReference:Mara Traders}}",
        "receivableBalance": 40,
        "payableBalance": 10,
        "netBalance": 30
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {
          "action": "PAYMENT_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        }
      ]
      """

  Scenario: A payment cannot be voided twice
    Given I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Again"}
      """
    Then the response status should be 400
    And the response error should contain "has already been voided"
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
    And LedgerEntryGroup table should have exactly 4 records in database
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 0.00    |
      | 001.001.002.001 | Trade Receivables | 30.00   |
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {
          "action": "PAYMENT_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {"action": "PAYMENT_VOIDED", "outcome": "FAILED", "saleId": "{{saleId}}", "failureCode": "PAY07"}
      ]
      """
