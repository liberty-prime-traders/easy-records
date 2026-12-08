@consumes-from-kafka
Feature: Recording what happens to a sale and its session
  As a manager
  I want every change to a sale session and its sale to be on record, including refused attempts
  So that I can see who did what and why something did not go through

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

  Scenario: A walk-in payment taken off before the sale is confirmed is recorded as removed, by method name
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    Then the response status should be 200
    And I remember the response field "salePayments[0].identity.transientId" as "salePaymentIdentity"
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"salePayments": [{"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00, "voidedReason": null}]}
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"transientId": "{{salePaymentIdentity}}"}}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"salePayments": []}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {
          "action": "PAYMENT_REMOVED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"salePayments": [], "totals": {"paymentTotal": 0}}
      """

  Scenario: Taking a recorded payment off a confirmed sale is recorded as a void, not a removal
    Given I POST to /secured/sale-sessions with payload:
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
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    Then the response status should be 200
    And Sale activity should match example:
      """json
      {
        "action": "PAYMENT_VOIDED",
        "outcome": "SUCCEEDED",
        "sessionId": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
      }
      """
    And Sale activity should not match example:
      """json
      {"action": "PAYMENT_REMOVED"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [
          {
            "identity": {"id": "{{salePaymentId}}"},
            "paymentMethodId": "{{paymentMethodId:Till}}",
            "amount": 10.00,
            "voidedReason": "Wrong tender"
          }
        ]
      }
      """

  Scenario: A refused void of a recorded payment is recorded as a refused void
    Given I POST to /secured/sale-sessions with payload:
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
    And I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Again"}
      """
    Then the response status should be 400
    And Sale activity should match example:
      """json
      {
        "action": "PAYMENT_VOIDED",
        "outcome": "FAILED",
        "sessionId": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "failureCode": "PAY07"
      }
      """
    And SalePaymentVoid table should have exactly 1 records in database
    And Sale activity should not match example:
      """json
      {"action": "PAYMENT_REMOVED"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [
          {"identity": {"id": "{{salePaymentId}}"}, "amount": 10.00, "voidedReason": "Wrong tender"}
        ]
      }
      """
