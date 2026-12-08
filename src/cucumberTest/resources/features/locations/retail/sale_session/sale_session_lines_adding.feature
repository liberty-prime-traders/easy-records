@consumes-from-kafka
Feature: Lines in a sale session
  As a cashier
  I want to add, change and remove lines and see what is in stock
  So that I know the total and whether the goods are there before I confirm anything

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand

  Scenario: Adding a line prices it from the product and shows what is in stock
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [
          {
            "productLabel": "{{locationProductReference:Milk}} - Dairy - Milk",
            "quantity": 3,
            "unitPrice": 10.00,
            "lineTotal": 30.00,
            "quantityOnHand": 12,
            "quantityReserved": 0,
            "quantityAvailable": 12
          }
        ],
        "totals": {
          "subtotal": 30.00,
          "receivableTotal": 30.00,
          "balance": 30.00
        }
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "productLabel": "{{locationProductReference:Milk}} - Dairy - Milk",
            "userProvidedQuantity": 3,
            "defaultSalePrice": 10.00,
            "lineTotal": 30.00
          }
        ],
        "totals": {
          "subtotal": 30.00,
          "receivableTotal": 30.00,
          "balance": 30.00
        }
      }
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"saleLines": [{"quantity": 3, "lineTotal": 30.00}], "totals": {"subtotal": 30.00}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "SALE_STARTED",
          "outcome": "SUCCEEDED"
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "details": {
            "product": "{{locationProductReference:Milk}} - Milk",
            "quantity": "3 Pieces"
          }
        }
      ]
      """

  Scenario: A product without a default sale price cannot be added as a line
    Given a product named "Butter" exists
    And the location product named "Butter" is available
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Butter}}", "quantity": 1}]}
      """
    Then the response status should be 400
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [],
        "totals": {
          "subtotal": 0,
          "balance": 0
        }
      }
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"saleLines": [], "totals": {"subtotal": 0}}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "SALE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "saleId": null
        },
        {
          "action": "LINE_ADDED",
          "outcome": "FAILED",
          "sessionId": "{{saleSessionId}}",
          "failureCode": "LIN08",
          "failureMessage": "Product {{locationProductReference:Butter}} - Dairy - Butter has no default sale price"
        }
      ]
      """
