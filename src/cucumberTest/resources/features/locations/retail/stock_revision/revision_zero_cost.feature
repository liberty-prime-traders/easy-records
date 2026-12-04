@consumes-from-kafka
Feature: Revising a delivery line that cost nothing
  As a manager
  I want a line whose cost was corrected to zero to be revised again
  So that the sales that took free stock are restated once the real cost is known

  # A delivery cannot be recorded at a unit cost of 0.00, but a revision may set one, so the zero-cost layer is
  # made by revising a 5.00 line down to 0.00. 4 of the 10 Pieces are then sold at a cost of 0.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Sample sachet" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Sample sachet" is available
    And the location product "{{locationProductId:Sample sachet}}" is priced at "3.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                              | quantity | unit cost |
      | {{locationProductId:Sample sachet}}  | 20       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                           | quantity | unit cost | line          |
      | {{purchaseLineId:Sample sachet}}  | 10       | 5.00      | Sample sachet |
    And the location product named "Sample sachet" should have "10" on hand
    And I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sample sachet}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 0.00,
        "reason": "Supplier gave the sachets free"
      }
      """
    And the response status should be 200
    And I remember the response field "deliveries.lines.flatten().find { it.status == 'ACTIVE' }.id" as "freeLineId"
    And a sale session for "{{customerId:Abel Mutua}}" has "4" of "{{locationProductId:Sample sachet}}"
    And the sale session is confirmed
    And the location product named "Sample sachet" should have "6" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 0.00, "status": "ACTIVE"}
      ]
      """

  Scenario: A real cost on the free line restates the sale that took free stock
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{freeLineId}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 2.50,
        "reason": "Supplier invoiced the sachets after all"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "10 Pieces at KES 0.00 becomes 10 Pieces at KES 2.50.",
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -10.00}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 25.00},
              {"accountText": "Trade Payables (increases)", "credit": 25.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 10.00},
              {"accountText": "Inventory (decreases)", "credit": 10.00}
            ]
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {"effect": "^Cost of goods sold goes from KES 0\\.00 to KES 10\\.00 .*$"}
        ]
      }
      """
    And StockRevision table should have exactly 1 records in database

  Scenario: Keeping the free cost changes nothing
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{freeLineId}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 0.00,
        "reason": "Nothing to change"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "10 Pieces at KES 0.00 becomes 10 Pieces at KES 0.00.",
        "blocksSave": false,
        "transactions": [],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 1 records in database
