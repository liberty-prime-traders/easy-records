@consumes-from-kafka
Feature: A revision touches only the revised product
  As a manager
  I want revising one product's delivery line to leave other products on the same purchase alone
  So that a correction to Sugar never moves the stock, the lines or the sales of Flour

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Sugar" exists
    And a product named "Flour" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Sugar" is available
    And the location product named "Flour" is available
    And the location product "{{locationProductId:Sugar}}" is priced at "10.00"
    And the location product "{{locationProductId:Flour}}" is priced at "10.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                      | quantity | unit cost |
      | {{locationProductId:Sugar}}  | 40       | 8.00      |
      | {{locationProductId:Flour}}  | 40       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost | line  |
      | {{purchaseLineId:Sugar}} | 20       | 8.00      | Sugar |
      | {{purchaseLineId:Flour}} | 20       | 8.00      | Flour |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Sugar}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "5" of "{{locationProductId:Flour}}"
    And the sale session is confirmed

  Scenario: Revising Sugar leaves Flour's stock, layer, delivery line and sale cost as they were
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And the location product named "Sugar" should have "6" on hand
    And the location product named "Flour" should have "15" on hand
    And StockRevision table should have exactly 1 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "REPLACED"},
        {"cogsTotal": 36.00, "status": "ACTIVE"},
        {"cogsTotal": 40.00, "status": "ACTIVE"}
      ]
      """
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 4.00   |
      | 001.001.003 | Inventory          | credit | 4.00   |
