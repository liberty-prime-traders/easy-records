@consumes-from-kafka
Feature: Revising a delivery of a product whose base unit is a multiple of a piece
  As a manager
  I want a delivery counted in a multi-piece base unit to be revised in that unit
  So that stock, sales and what we owe follow the corrected quantity

  # Pens use the system Dozen (12 Pieces) as their base unit. 10 Dozens at 96.00 cost 960.00.
  # A sale of 1 Dozen costs 96.00. The sale of 5 Pieces is not covered: sale lines are added in the base unit only.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "dz" is selected
    And a product named "Pens" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Pens" is available
    And the location product "{{locationProductId:Pens}}" is priced at "150.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                      | quantity | unit cost |
      | {{locationProductId:Pens}}   | 20       | 96.00     |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Pens}} | 10       | 96.00     | Pens |
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Pens}}"
    And the sale session is confirmed
    And the location product named "Pens" should have "9" on hand

  Scenario: Eight dozens at 100.00 restates the dozen sold and lowers what we owe by 160.00
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Pens}}",
        "userProvidedQuantityDelivered": 8,
        "unitId": "{{unitValue}}",
        "unitCost": 100.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "10 Dozens at KES 96.00 becomes 8 Dozens at KES 100.00.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -4.00}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 160.00},
              {"accountText": "Inventory (decreases)", "credit": 160.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 4.00},
              {"accountText": "Inventory (decreases)", "credit": 4.00}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 96\\.00 to KES 100\\.00 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database

  Scenario: Saving leaves seven dozens in stock
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Pens}}",
        "userProvidedQuantityDelivered": 8,
        "unitId": "{{unitValue}}",
        "unitCost": 100.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And the location product named "Pens" should have "7" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 96.00, "status": "REPLACED"}, {"cogsTotal": 100.00, "status": "ACTIVE"}]
      """
