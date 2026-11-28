@consumes-from-kafka
Feature: Product sales report
  As a manager
  I want to see what each product sold for, what it cost and what was left after discounts
  So that I know which products earn their keep

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Bread" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And the location product named "Milk" is available
    And the location product named "Bread" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 5        | 4.00      |
      | 10       | 6.00      |
    And the location product named "Milk" should have "15" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "7" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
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
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the sale is voided with reason "Customer cancelled"
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft

  Scenario: The summary counts only confirmed sales and reports net sales, cost and profit per product
    When I POST to /secured/sales/product-report/summary with payload:
      """json
      {
        "locationProductIds": ["{{locationProductId:Milk}}", "{{locationProductId:Bread}}"],
        "from": "{{dayAgo}}",
        "before": "{{dayAhead}}"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {
          "productName": "Milk",
          "productGroupName": "Dairy",
          "lineCount": 2,
          "baseQuantity": 10,
          "baseQuantityText": "10 Pieces",
          "grossSales": 100.00,
          "discountTotal": -3.00,
          "surchargeTotal": 0,
          "netSales": 97.00,
          "cogs": 50.00,
          "grossProfit": 47.00
        },
        {"productName": "Bread", "lineCount": 0, "baseQuantity": 0, "grossSales": 0, "cogs": 0}
      ]
      """

  Scenario: The lines list each sale newest first with its own cost, discount and profit
    When I POST to /secured/sales/product-report/{{locationProductId:Milk}}/lines with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"from": "{{dayAgo}}", "before": "{{dayAhead}}"}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "contents": [
          {
            "baseQuantity": 3,
            "grossSales": 30.00,
            "netSales": 27.00,
            "cogs": 18.00,
            "grossProfit": 9.00,
            "adjustments": [{"reasonName": "Loyalty Reward", "direction": "DISCOUNT", "amount": -3.00}]
          },
          {
            "baseQuantity": 7,
            "grossSales": 70.00,
            "netSales": 70.00,
            "cogs": 32.00,
            "grossProfit": 38.00,
            "adjustments": []
          }
        ]
      }
      """
