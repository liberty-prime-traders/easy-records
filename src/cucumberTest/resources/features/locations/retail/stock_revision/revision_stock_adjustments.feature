@consumes-from-kafka
Feature: Revising a delivery line whose stock was taken by stock adjustments
  As a manager
  I want the cost of internal use and write-offs taken from a delivery to follow the corrected cost
  So that the expense accounts and the stock value agree with the revised line

  # Honey: 20 at 8.00. An internal use adjustment of 2 Pieces (16.00) and an Other decrease of 1 Piece (8.00)
  # leave 17 Pieces.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Honey" exists
    And a supplier named "Acme Dairy" exists
    And the location product named "Honey" is available
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                      | quantity | unit cost |
      | {{locationProductId:Honey}}  | 50       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost | line  |
      | {{purchaseLineId:Honey}} | 20       | 8.00      | Honey |
    And the location product named "Honey" should have "20" on hand
    And I POST to /secured/stock-movement-reasons with payload:
      """json
      {"name": "Spoiled", "movementTypes": ["STOCK_ADJUSTMENT_DECREASE"]}
      """
    And I remember the response field "id" as "spoiledReasonId"
    And I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "INTERNAL_USE",
        "quantity": 2,
        "unitId": "{{unitValue}}",
        "note": "Staff breakfast"
      }
      """
    And the response status should be 200
    And I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "OTHER",
        "direction": "DECREASE",
        "quantity": 1,
        "unitId": "{{unitValue}}",
        "stockMovementReasonId": "{{spoiledReasonId}}"
      }
      """
    And the response status should be 200
    And the location product named "Honey" should have "17" on hand

  Scenario: A dearer line restates both adjustments and moves the expense accounts
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Honey}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier raised the price"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "changeSummary": "20 Pieces at KES 8.00 becomes 20 Pieces at KES 10.00.",
        "blocksSave": false,
        "transactions": [
          {"netProfitChange": -4.00},
          {"netProfitChange": -2.00}
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 40.00},
              {"accountText": "Trade Payables (increases)", "credit": 40.00}
            ]
          },
          {
            "source": "Stock adjustment restatement",
            "lines": [
              {"accountText": "Shrinkage & Losses (increases)", "debit": 2.00},
              {"accountText": "Internal Use Expense (increases)", "debit": 4.00},
              {"accountText": "Inventory (decreases)", "credit": 6.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Honey" should have "17" on hand

  Scenario: A cheaper line gives profit back and the lines read green
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Honey}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 7.00,
        "reason": "Supplier lowered the price"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "transactions": [
          {"netProfitChange": 2.00},
          {"netProfitChange": 1.00}
        ]
      }
      """

  Scenario: Saving posts the purchase revision and one adjustment restatement
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Honey}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier raised the price"
      }
      """
    Then the response status should be 200
    And the location product named "Honey" should have "17" on hand
    And the ledger entries of the only "STOCK_ADJUSTMENT_RESTATEMENT" group should be exactly:
      | account     | name                 | type   | amount |
      | 005.011     | Shrinkage & Losses   | debit  | 2.00   |
      | 005.015     | Internal Use Expense | debit  | 4.00   |
      | 001.001.003 | Inventory            | credit | 6.00   |
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And the account balances should be:
      | account     | name                 | balance |
      | 001.001.003 | Inventory            | 170.00  |
      | 002.001.001 | Trade Payables       | 200.00  |
      | 005.011     | Shrinkage & Losses   | 10.00   |
      | 005.015     | Internal Use Expense | 20.00   |
