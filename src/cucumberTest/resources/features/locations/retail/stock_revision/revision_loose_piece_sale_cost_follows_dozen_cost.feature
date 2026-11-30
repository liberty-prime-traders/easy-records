@consumes-from-kafka
Feature: Revising a delivery counted in dozens when part of it was sold in loose pieces
  As a manager
  I want a sale of loose pieces from a dozen-counted delivery to be restated by what it really took
  So that the cost of the five pieces follows the new cost per dozen to the cent

  # Pens use the system Dozen (12 Pieces) as their base unit. 10 Dozens at 96.00 cost 960.00, 8.00 a Piece.
  # A sale of 1 Dozen costs 96.00 and a sale of 5 Pieces costs 40.00. That leaves 103 Pieces, which read as
  # 8 Dozens 1 Half Dozen 1 Piece. At 8 Dozens for 100.00 a Dozen the Piece costs 8.3333, so the 5 Pieces cost 41.67.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "dz" is selected
    And the system unit "pc" is selected
    And a product named "Pens" with base unit "{{unitValue:dz}}" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Pens" is available
    And the location product "{{locationProductId:Pens}}" is priced at "150.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                    | quantity | unit cost | unit                |
      | {{locationProductId:Pens}} | 20       | 96.00     | {{unitValue:dz}}    |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | unit             | line |
      | {{purchaseLineId:Pens}} | 10       | 96.00     | {{unitValue:dz}} | Pens |
    And a sale session for "{{customerId:Mara Traders}}" has lines:
      | product                    | quantity | line  |
      | {{locationProductId:Pens}} | 1        | Dozen |
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has lines:
      | product                    | quantity | unit             | line   |
      | {{locationProductId:Pens}} | 5        | {{unitValue:pc}} | Pieces |
    And the sale session is confirmed
    And the location product named "Pens" should show "8 Dozens 1 Half Dozen 1 Piece" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 96.00, "status": "ACTIVE"}, {"cogsTotal": 40.00, "status": "ACTIVE"}]
      """

  Scenario: Eight dozens at 100.00 restates the dozen to 100.00 and the five pieces to 41.67
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Pens}}",
        "userProvidedQuantityDelivered": 8,
        "unitId": "{{unitValue:dz}}",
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
          {"documentReference": "{{saleReference->0}}/{{saleLineReference:Dozen}}", "netProfitChange": -4.00},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference:Pieces}}", "netProfitChange": -1.67}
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
              {"accountText": "Cost of Goods Sold (increases)", "debit": 5.67},
              {"accountText": "Inventory (decreases)", "credit": 5.67}
            ]
          }
        ]
      }
      """
    And StockRevision table should have no records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 96.00, "status": "ACTIVE"}, {"cogsTotal": 40.00, "status": "ACTIVE"}]
      """
    And the location product named "Pens" should show "8 Dozens 1 Half Dozen 1 Piece" on hand

  Scenario: Saving restates both sales and leaves 6 dozens and 7 pieces in stock
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Pens}}",
        "userProvidedQuantityDelivered": 8,
        "unitId": "{{unitValue:dz}}",
        "unitCost": 100.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And the location product named "Pens" should show "6 Dozens 1 Half Dozen 1 Piece" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 96.00, "status": "REPLACED"},
        {"cogsTotal": 100.00, "status": "ACTIVE"},
        {"cogsTotal": 40.00, "status": "REPLACED"},
        {"cogsTotal": 41.67, "status": "ACTIVE"}
      ]
      """
