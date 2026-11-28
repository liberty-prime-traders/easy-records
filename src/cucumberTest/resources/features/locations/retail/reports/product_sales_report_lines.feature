@consumes-from-kafka
Feature: Product sales report lines with adjustments
  As a manager
  I want a line that carries several adjustments to count once, and only its own adjustments to show
  So that the figures are not multiplied by adjustments or polluted by discounts on the whole order

  # Milk costs 4.00 a piece. Sale A: 3 pieces for 30.00 with a 10% discount (3.00) and a 5% surcharge (1.50) on the line
  # and a 10% discount (3.00) on the whole order. Sale B: 2 pieces for 20.00 with no adjustment.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And the adjustment reason "Rush / Priority Processing" is remembered
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 4.00      |
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {"transientId": "{{saleLineIdentity}}"},
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {"transientId": "{{saleLineIdentity}}"},
        "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
        "direction": "SURCHARGE",
        "percentage": 5.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Milk}}"
    And the sale session is confirmed

  Scenario: A line with a discount and a surcharge counts once, and a discount on the whole order is left out
    When I POST to /secured/sales/product-report/summary with payload:
      """json
      {"locationProductIds": ["{{locationProductId:Milk}}"], "from": "{{dayAgo}}", "before": "{{dayAhead}}"}
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {
          "productName": "Milk", "lineCount": 2, "baseQuantity": 5, "grossSales": 50.00, "discountTotal": -3.00,
          "surchargeTotal": 1.50, "netSales": 48.50, "cogs": 20.00, "grossProfit": 28.50
        }
      ]
      """

  Scenario: Lines page newest first by cursor and each shows only its own line adjustments
    When I POST to /secured/sales/product-report/{{locationProductId:Milk}}/lines with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 1,
        "parameters": {"from": "{{dayAgo}}", "before": "{{dayAhead}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "hasMore": true,
        "contents": [
          {"baseQuantity": 2, "grossSales": 20.00, "netSales": 20.00, "cogs": 8.00, "adjustments": []}
        ]
      }
      """
    And I remember the response field "currentCursor" as "searchCursor"
    When I POST to /secured/sales/product-report/{{locationProductId:Milk}}/lines with payload:
      """json
      {
        "previousCursor": "{{searchCursor}}",
        "requestedSize": 1,
        "parameters": {"from": "{{dayAgo}}", "before": "{{dayAhead}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "hasMore": false,
        "contents": [
          {
            "baseQuantity": 3, "grossSales": 30.00, "netSales": 28.50, "cogs": 12.00, "grossProfit": 16.50,
            "adjustments": [
              {"reasonName": "Loyalty Reward", "direction": "DISCOUNT", "amount": -3.00},
              {"reasonName": "Rush / Priority Processing", "direction": "SURCHARGE", "amount": 1.50}
            ]
          }
        ]
      }
      """
