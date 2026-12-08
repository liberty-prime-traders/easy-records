@consumes-from-kafka
Feature: Payments on a named customer's sale are posted at once
  As a cashier
  I want a payment I take for a named customer to be posted as soon as it is taken
  So that the sale records what was paid without waiting for confirmation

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

  Scenario: A named customer's first payment saves the draft and is posted at once
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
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
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00}],
        "totals": {"paymentTotal": 10.00, "balance": 20.00}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DRAFT"}
      """
    And SalePayment table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "amount": 10.00}]
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 10.00}]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "salePayments": [{"amount": 10.00, "identity": {"id": "{{salePaymentId}}"}}],
        "totals": {"paymentTotal": 10.00, "balance": 20.00}
      }
      """

  Scenario: A later payment on a named customer's draft is posted at once
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 5.00}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "salePayments": [
          {"paymentMethod": "Till", "amount": 10.00, "identity": {"isPersisted": true}},
          {"paymentMethod": "Till", "amount": 5.00, "identity": {"isPersisted": true}}
        ],
        "totals": {"paymentTotal": 15.00, "balance": 15.00}
      }
      """
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "amount": 10.00},
        {"saleId": "{{saleId}}", "amount": 5.00}
      ]
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 10.00},
        {"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 5.00}
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [
          {"amount": 10.00, "identity": {"id": "^.+$"}},
          {"amount": 5.00, "identity": {"id": "^.+$"}}
        ],
        "totals": {"paymentTotal": 15.00, "balance": 15.00}
      }
      """

  Scenario: A payment on a confirmed sale is posted at once and writes no intent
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
    And I remember the response field "id" as "paymentSessionId"
    When I POST to /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    Then the response status should be 200
    And SalePayment table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "amount": 10.00}]
      """
    And SalePaymentIntent table should have no records in database
    And the Redis sale session {{paymentSessionId}} holds exactly:
      """json
      {
        "originalStatus": "CONFIRMED",
        "salePayments": [{"amount": 10.00, "identity": {"id": "^.+$"}}]
      }
      """
    And the Redis sale session {{saleSessionId}} is not stored
