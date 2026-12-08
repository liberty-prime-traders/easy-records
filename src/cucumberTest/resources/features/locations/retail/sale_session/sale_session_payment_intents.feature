@consumes-from-kafka
Feature: Payments held on a draft sale until they are posted
  As a cashier
  I want a payment I take on a draft to be kept safely without being posted early
  So that a lost session never loses money, and a walk-in payment is only posted when the sale is confirmed

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a sale customer named "Joy Stores" exists
    And a payment method named "Till" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand

  Scenario: The first payment on a walk-in sale saves the draft and keeps the money as a pending intent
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
      {
        "paymentMethodId": "{{paymentMethodId:Till}}",
        "amount": 30.00,
        "reference": "Till slip 4",
        "paymentDate": "{{halfDayAgo}}"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "walkInCustomer": true,
        "saleStatus": "DRAFT",
        "salePayments": [{"paymentMethod": "Till", "amount": 30.00, "reference": "Till slip 4", "paymentDate": "^.+$"}],
        "totals": {"receivableTotal": 30.00, "paymentTotal": 30.00, "balance": 0}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DRAFT"}
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}",
          "status": "PENDING",
          "amount": 30.00,
          "paymentMethodId": "{{paymentMethodId:Till}}",
          "reference": "Till slip 4",
          "paymentDate": "^.+$"
        }
      ]
      """
    And SalePayment table should have no records in database

  Scenario: Saving a walk-in draft posts no payment and leaves the intent pending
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
    When I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DRAFT", "salePayments": [{"paymentMethod": "Till", "amount": 30.00}]}
      """
    And SalePayment table should have no records in database
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "PENDING", "amount": 30.00}]
      """

  Scenario: Confirming a walk-in sale posts its payment and confirms the intent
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
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "CONFIRMED", "paymentStatus": "FULLY_SETTLED", "totals": {"paymentTotal": 30.00, "balance": 0}}
      """
    And SalePayment table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "amount": 30.00, "paymentMethodId": "{{paymentMethodId:Till}}"}]
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 30.00}]
      """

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

  Scenario: Switching a walk-in sale with payments to a customer posts every payment at once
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
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And SalePayment table should have no records in database
    And SalePaymentIntent table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "status": "PENDING", "amount": 20.00},
        {"saleId": "{{saleId}}", "status": "PENDING", "amount": 10.00}
      ]
      """
    When I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "contactId": "{{customerId:Mara Traders}}",
        "walkInCustomer": false,
        "salePayments": [
          {"amount": 20.00, "identity": {"isPersisted": true}},
          {"amount": 10.00, "identity": {"isPersisted": true}}
        ],
        "totals": {"paymentTotal": 30.00, "balance": 0}
      }
      """
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "amount": 20.00},
        {"saleId": "{{saleId}}", "amount": 10.00}
      ]
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 20.00},
        {"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 10.00}
      ]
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

  Scenario: Two payments sent together on a new walk-in sale save one draft and keep one intent
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments twice at the same time with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 30.00}
      """
    Then the response status should be 400
    And the response error message should be "Cannot add a payment because the sale is DRAFT"
    And Sale table should have exactly 1 records in database
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"status": "PENDING", "amount": 30.00}]
      """
