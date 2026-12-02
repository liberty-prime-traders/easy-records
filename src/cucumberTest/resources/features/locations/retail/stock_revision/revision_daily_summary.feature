@consumes-from-kafka
Feature: What a revision does to the daily business summary
  As a manager
  I want the daily summary to show the restated cost of goods sold and keep the purchase correction out of profit
  So that the profit I read matches the corrected stock costs

  # Milk: 10 at 8.00 and 50 at 9.00. Sales of 4 and 3 for 70.00 cost 56.00. Revising the first line to 6 at 10.00
  # restates the sales to 69.00 and lowers what we owe by 20.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Milk}} | 10       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 8.00      | Milk |
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 50       | 9.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the ledger group for "{{saleReference}}" should have source type "SALE"
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the ledger group for "{{saleReference}}" should have source type "SALE"

  Scenario: Before the revision the summary shows the original cost of goods sold
    When I POST to /secured/daily-business-summary/performance with payload:
      """json
      {"from": "{{yesterday}}", "before": "{{tomorrow}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"grossSales": 70.00, "costOfGoodsSold": 56.00, "netProfit": 14.00}}
      """

  Scenario: The revision lifts cost of goods sold by 13.00 and profit falls by the same
    Given I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    And the response status should be 200
    And exactly 1 "SALE_COGS_RESTATEMENT" ledger group should have been posted
    When I POST to /secured/daily-business-summary/performance with payload:
      """json
      {"from": "{{yesterday}}", "before": "{{tomorrow}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"grossSales": 70.00, "costOfGoodsSold": 69.00, "netProfit": 1.00}}
      """

  Scenario: Days before the revision keep their figures
    Given I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    And the response status should be 200
    And exactly 1 "SALE_COGS_RESTATEMENT" ledger group should have been posted
    When I POST to /secured/daily-business-summary/performance with payload:
      """json
      {"from": "{{yesterday}}", "before": "{{today}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"totals": {"grossSales": 0.00, "costOfGoodsSold": 0.00, "netProfit": 0.00}}
      """
