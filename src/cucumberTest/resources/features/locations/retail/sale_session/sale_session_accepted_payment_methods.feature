@consumes-from-kafka
Feature: Payment methods accepted at point of sale on a sale session
  As a cashier
  I want a sale to take payments only by methods accepted at point of sale
  So that a method kept for back-office use never takes a payment at the till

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
    And I POST to /secured/payment-methods with payload:
      """json
      {"name": "Cheque", "accountCode": "001.001.001", "acceptedAtPointOfSale": false}
      """
    And I remember the response field "id" as "chequeId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """

  Scenario: A payment method not accepted at point of sale cannot take a payment on a confirmed sale
    Given I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "paymentSessionId"
    And I POST to /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And the response status should be 200
    When I POST to /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{chequeId}}", "amount": 5.00}
      """
    Then the response status should be 400
    And the response error message should be "Cheque is not accepted at Point of Sale"
    And SalePayment table should contain exactly these records:
      """json
      [{"saleId": "{{saleId}}", "amount": 10.00, "paymentMethodId": "{{paymentMethodId:Till}}"}]
      """

  Scenario: A payment method is refused on a session until it is accepted at point of sale
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{chequeId}}", "amount": 5.00}
      """
    Then the response status should be 400
    And the response error message should be "Cheque is not accepted at Point of Sale"
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"salePayments": []}
      """
    When I PUT into /secured/payment-methods with payload:
      """json
      {"id": "{{chequeId}}", "acceptedAtPointOfSale": true}
      """
    Then the response status should be 200
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{chequeId}}", "amount": 5.00}
      """
    Then the response status should be 200
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"salePayments": [{"amount": 5.00, "paymentMethodId": "{{chequeId}}", "identity": {"id": "^.+$"}}]}
      """
