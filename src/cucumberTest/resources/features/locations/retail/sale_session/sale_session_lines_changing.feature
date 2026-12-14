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

  Scenario: Changing a line quantity reprices it and removing the line empties the sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 5, "unitId": "{{unitValue}}"}
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 5, "unitPrice": 10.00, "lineTotal": 50.00}],
        "totals": {"subtotal": 50.00, "receivableTotal": 50.00, "balance": 50.00}
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "userProvidedQuantity": 5,
            "defaultSalePrice": 10.00,
            "lineTotal": 50.00
          }
        ],
        "totals": {
          "subtotal": 50.00,
          "balance": 50.00
        }
      }
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{saleLineIdentity}}"}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"subtotal": 0, "receivableTotal": 0, "balance": 0}}
      """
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
          "outcome": "SUCCEEDED"
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED"
        },
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "details": {
            "product": "{{locationProductReference:Milk}} - Milk",
            "before": "3 Pieces",
            "after": "5 Pieces"
          }
        },
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "details": {
            "product": "{{locationProductReference:Milk}} - Milk"
          }
        }
      ]
      """
