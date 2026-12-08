@consumes-from-kafka
Feature: Taking payments on a confirmed sale
  As a cashier
  I want to record what the customer pays after the sale
  So that the sale shows what is still owed and the till and the customer's balance agree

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

  Scenario: Part payments after the sale reduce what is owed until the sale is fully settled
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "CONFIRMED",
        "paymentStatus": "PARTIALLY_SETTLED",
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00}],
        "totals": {"receivableTotal": 30.00, "paymentTotal": 10.00, "balance": 20.00}
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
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
    And SalePayment table should have exactly 1 records in database
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"paymentStatus": "PARTIALLY_SETTLED"}
      """
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 10.00   |
      | 001.001.002.001 | Trade Receivables | 20.00   |
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 20.00}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"paymentStatus": "FULLY_SETTLED", "totals": {"paymentTotal": 30.00, "balance": 0}}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [
          {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00, "voidedReason": null},
          {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 20.00, "voidedReason": null}
        ],
        "totals": {
          "receivableTotal": 30.00,
          "paymentTotal": 30.00,
          "balance": 0.00
        }
      }
      """
    And SalePayment table should have exactly 2 records in database
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 30.00   |
      | 001.001.002.001 | Trade Receivables | 0.00    |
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
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 20.00"}
        }
      ]
      """

  Scenario: A payment above what is still owed is refused and nothing is recorded
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 20.01}
      """
    Then the response status should be 400
    And the response error message should be "Payment of KES 20.01 would exceed remaining balance of KES 20.00"
    And SalePayment table should have exactly 1 records in database
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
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
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"paymentStatus": "PARTIALLY_SETTLED"}
      """
    And the account balances should be:
      | account         | name              | balance |
      | 001.001.001     | Cash              | 10.00   |
      | 001.001.002.001 | Trade Receivables | 20.00   |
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
          "action": "PAYMENT_ADDED",
          "outcome": "FAILED",
          "saleId": "{{saleId}}",
          "failureCode": "PAY06",
          "failureMessage": "Payment of KES 20.01 would exceed remaining balance of KES 20.00"
        }
      ]
      """
