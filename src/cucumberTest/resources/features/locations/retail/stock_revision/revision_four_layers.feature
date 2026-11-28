@consumes-from-kafka
Feature: Previewing a revision of one of four stock layers that three sales drew from
  As a manager
  I want only the sales whose cost really moves to be listed
  So that a correction to one delivery is not blamed on sales that took stock from another

  # Four deliveries of 10 at 5.00, 6.00, 7.00 and 8.00 against one order of 40.
  # Sale 1 takes 8 from D1 (40.00).
  # Sale 2 takes 2 from D1 and 4 from D2 (34.00).
  # Sale 3 takes 6 from D2, 3 from D3 (57.00).
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Salt" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Salt" is available
    And the location product "{{locationProductId:Salt}}" is priced at "15.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                    | quantity | unit cost |
      | {{locationProductId:Salt}} | 40       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Salt}} | 10       | 5.00      | D1   |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Salt}} | 10       | 6.00      | D2   |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost |
      | {{purchaseLineId:Salt}} | 10       | 7.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost |
      | {{purchaseLineId:Salt}} | 10       | 8.00      |
    And a sale session for "{{customerId:Abel Mutua}}" has "8" of "{{locationProductId:Salt}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "6" of "{{locationProductId:Salt}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "9" of "{{locationProductId:Salt}}"
    And the sale session is confirmed
    And the location product named "Salt" should have "17" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{deliveryReference->0}}", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "costRemaining": 0.00
        },
        {
          "documentReference": "{{deliveryReference->1}}", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "costRemaining": 0.00
        },
        {
          "documentReference": "{{deliveryReference->2}}", "storageBatchSize": 10, "storageQuantityRemaining": 7,
          "costRemaining": 49.00
        },
        {
          "documentReference": "{{deliveryReference->3}}", "storageBatchSize": 10, "storageQuantityRemaining": 10,
          "costRemaining": 80.00
        }
      ]
      """
    # A movement's remaining quantity is the product's running balance; the layer shows in the cost per piece.
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "storageRemainingQuantity": 10,
          "movedCost": 50.00
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "storageRemainingQuantity": 20,
          "movedCost": 60.00
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "storageRemainingQuantity": 30,
          "movedCost": 70.00
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "storageRemainingQuantity": 40,
          "movedCost": 80.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}",
          "detailReference": "{{saleLineReference->0}}", "storageMovedQuantity": 8,
          "storageRemainingQuantity": 32, "movedCost": 40.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "detailReference": "{{saleLineReference->1}}", "storageMovedQuantity": 2,
          "storageRemainingQuantity": 30, "movedCost": 10.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "detailReference": "{{saleLineReference->1}}", "storageMovedQuantity": 4,
          "storageRemainingQuantity": 26, "movedCost": 24.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "detailReference": "{{saleLineReference->2}}", "storageMovedQuantity": 6,
          "storageRemainingQuantity": 20, "movedCost": 36.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "detailReference": "{{saleLineReference->2}}", "storageMovedQuantity": 3,
          "storageRemainingQuantity": 17, "movedCost": 21.00
        }
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 40.00, "status": "ACTIVE"},
        {"cogsTotal": 34.00, "status": "ACTIVE"},
        {"cogsTotal": 57.00, "status": "ACTIVE"}
      ]
      """

  Scenario: Cutting the second delivery moves only the sale that took the part nobody else covers
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:D2}}",
        "userProvidedQuantityDelivered": 4,
        "unitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "10 Pieces at KES 6.00 becomes 4 Pieces at KES 6.00.",
        "blocksSave": false,
        "transactions": [
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->2}}/{{saleLineReference->2}}",
            "description": "Sale that took 6 Pieces from this delivery.",
            "effect": "^Cost of goods sold goes from KES 36\\.00 to KES 42\\.00 for the 6 Pieces taken from this delivery\\. This delivery has none of it left, so all of it is priced from other deliveries at their own cost\\.$",
            "netProfitChange": -6.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 36.00},
              {"accountText": "Inventory (decreases)", "credit": 36.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 6.00},
              {"accountText": "Inventory (decreases)", "credit": 6.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 40.00, "status": "ACTIVE"},
        {"cogsTotal": 34.00, "status": "ACTIVE"},
        {"cogsTotal": 57.00, "status": "ACTIVE"}
      ]
      """
    And no "SALE_COGS_RESTATEMENT" ledger group should exist

  Scenario: Cutting the first delivery moves the two sales that drew from it and leaves the third alone
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:D1}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Counted again at the gate"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "changeSummary": "10 Pieces at KES 5.00 becomes 6 Pieces at KES 5.00.",
        "blocksSave": false,
        "transactions": [
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "description": "Sale that took 8 Pieces from this delivery.",
            "effect": "^Cost of goods sold goes from KES 40\\.00 to KES 44\\.00 for the 8 Pieces taken from this delivery\\. This delivery covers only 6 Pieces of it at its revised cost; the other 2 Pieces is priced from other deliveries at their own cost\\.$",
            "netProfitChange": -4.00
          },
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "description": "Sale that took 2 Pieces from this delivery.",
            "effect": "^Cost of goods sold goes from KES 10\\.00 to KES 14\\.00 for the 2 Pieces taken from this delivery\\. This delivery has none of it left, so all of it is priced from other deliveries at their own cost\\.$",
            "netProfitChange": -4.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 20.00},
              {"accountText": "Inventory (decreases)", "credit": 20.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 8.00},
              {"accountText": "Inventory (decreases)", "credit": 8.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
