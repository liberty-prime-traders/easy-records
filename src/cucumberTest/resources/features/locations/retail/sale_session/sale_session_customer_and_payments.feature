@consumes-from-kafka
Feature: The customer and the payments of a sale session
  As a cashier
  I want the customer to stay on the sale and payments to stop once it is paid in full
  So that a sale never loses its customer or collects more than it is worth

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

  Scenario: A draft session's customer cannot be cleared
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": null}
      """
    Then the response status should be 400
    And the response error message should be "Customer is required."
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"contactId": "{{customerId:Mara Traders}}", "contactLabel": "Mara Traders"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"header": {"contactId": "{{customerId:Mara Traders}}"}}
      """

  Scenario: A sale that is already paid in full takes no further payment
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
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 30.00}
      """
    And the response status should be 200
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 5.00}
      """
    Then the response status should be 400
    And the response error message should be "Cannot add a payment because the sale is DRAFT"
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"totals": {"receivableTotal": 30.00, "balance": 0}}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "salePayments": [{"amount": 30.00, "paymentMethodId": "{{paymentMethodId:Till}}", "identity": {"id": "^.+$"}}],
        "totals": {"paymentTotal": 30.00, "balance": 0}
      }
      """

  Scenario: The customer cannot change once a payment is posted on the sale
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
    And response contains details:
      """json
      {"uiOptions": {"canChangeContact": false}}
      """
    When I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Joy Stores}}"}
      """
    Then the response status should be 400
    And the response error message should be "The customer cannot change once the sale has a payment; copy the sale instead"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "header": {"contactId": "{{customerId:Mara Traders}}"},
        "salePayments": [{"amount": 10.00, "identity": {"id": "^.+$"}}]
      }
      """

  Scenario: Voiding a posted payment on a draft reopens its balance and leaves the sale a draft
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
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    When I DELETE from /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "paymentStatus": "UNPAID",
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00, "voidedReason": "Wrong tender"}]
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "salePayments": [{"amount": 10.00, "voidedReason": "Wrong tender", "identity": {"id": "{{salePaymentId}}"}}],
        "totals": {"paymentTotal": 0, "balance": 30.00}
      }
      """
    And SalePaymentVoid table should contain exactly these records:
      """json
      [{"salePaymentId": "{{salePaymentId}}", "reason": "Wrong tender"}]
      """
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DRAFT", "paymentStatus": "UNPAID"}
      """
    And SalePaymentIntent table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "status": "CONFIRMED", "amount": 10.00}]
      """

  Scenario: A voided payment still keeps the customer on the sale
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
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And I DELETE from /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    And the response status should be 200
    And response contains details:
      """json
      {
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00, "voidedReason": "Wrong tender"}],
        "uiOptions": {"canChangeContact": false}
      }
      """
    When I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Joy Stores}}"}
      """
    Then the response status should be 400
    And the response error message should be "The customer cannot change once the sale has a payment; copy the sale instead"
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "header": {"contactId": "{{customerId:Mara Traders}}"},
        "salePayments": [{"amount": 10.00, "voidedReason": "Wrong tender", "identity": {"id": "{{salePaymentId}}"}}]
      }
      """

  Scenario: Clearing the customer of a paid sale is refused as a clear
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
    When I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": null}
      """
    Then the response status should be 400
    And the response error message should be "Customer is required."
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "header": {"contactId": "{{customerId:Mara Traders}}"},
        "salePayments": [{"amount": 10.00, "identity": {"id": "^.+$"}}]
      }
      """

