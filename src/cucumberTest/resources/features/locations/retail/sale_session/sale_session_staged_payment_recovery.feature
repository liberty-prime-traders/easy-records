@consumes-from-kafka
Feature: Staged payments that are removed, discarded or recovered
  As a cashier
  I want a payment I take off a draft, or a draft I discard, to leave nothing behind
  So that a lost session brings back only the payments still on the sale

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

  Scenario: Removing a walk-in payment from the session cancels its intent
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 30.00}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "salePayments[0].identity.transientId" as "stagedPaymentKey"
    When I DELETE from /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"transientId": "{{stagedPaymentKey}}"}}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"salePayments": [], "totals": {"paymentTotal": 0, "balance": 30.00}}
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CANCELLED", "cancelReason": "REMOVED_IN_SESSION", "amount": 30.00}]
      """
    And SalePayment table should have no records in database
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"salePayments": [], "totals": {"paymentTotal": 0, "balance": 30.00}}
      """

  Scenario: Reopening a walk-in draft after its session is gone brings back the pending payment
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 30.00,
        "reference": "Till slip 4",
        "paymentDate": "{{halfDayAgo}}"
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I DELETE from /secured/sale-sessions/unsaved/{{saleSessionId}}
    And the response status should be 200
    And the Redis sale session {{saleSessionId}} is not stored
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "PENDING", "amount": 30.00}]
      """
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "salePayments": [{"paymentMethod": "Till", "amount": 30.00, "reference": "Till slip 4", "paymentDate": "^.+$"}],
        "totals": {"paymentTotal": 30.00, "balance": 0}
      }
      """
    And I remember the response field "id" as "reopenedSessionId"
    And the Redis sale session {{reopenedSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "salePayments": [{"amount": 30.00, "reference": "Till slip 4", "identity": {"id": null, "transientId": "^.+$"}}]
      }
      """
    When I POST to /secured/sale-sessions/{{reopenedSessionId}}/confirm
    Then the response status should be 200
    And SalePayment table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "amount": 30.00, "reference": "Till slip 4", "paymentDate": "^.+$"}]
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 30.00}]
      """
    And the Redis sale session {{reopenedSessionId}} is not stored

  Scenario: A walk-in payment removed before the session is lost does not come back when the draft is reopened
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 20.00}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "salePayments[0].identity.transientId" as "removedPaymentKey"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I DELETE from /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"transientId": "{{removedPaymentKey}}"}}
      """
    And the response status should be 200
    And I DELETE from /secured/sale-sessions/unsaved/{{saleSessionId}}
    And the response status should be 200
    And the Redis sale session {{saleSessionId}} is not stored
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00}],
        "totals": {"paymentTotal": 10.00, "balance": 20.00}
      }
      """
    And I remember the response field "id" as "reopenedSessionId"
    And the Redis sale session {{reopenedSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "salePayments": [{"amount": 10.00, "identity": {"id": null, "transientId": "^.+$"}}],
        "totals": {"paymentTotal": 10.00, "balance": 20.00}
      }
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "status": "CANCELLED", "cancelReason": "REMOVED_IN_SESSION", "amount": 20.00},
        {"saleId": "{{saleId}}", "status": "PENDING", "amount": 10.00}
      ]
      """
    And SalePayment table should have no records in database

  Scenario: Discarding a draft cancels its pending payment
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 30.00}
      """
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer left"}
      """
    Then the response status should be 200
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DISCARDED"}
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CANCELLED", "cancelReason": "SALE_VOIDED", "amount": 30.00}]
      """
    And SalePayment table should have no records in database
    And the Redis sale session {{saleSessionId}} is not stored
