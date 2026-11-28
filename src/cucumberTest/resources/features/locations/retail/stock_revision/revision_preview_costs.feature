@consumes-from-kafka
Feature: Previewing a delivery line revision after two sales used its stock
  As a manager
  I want the preview to show each sale's new cost and the ledger entries for a cheaper, dearer, unchanged or removed line
  So that I know what a correction does to profit before I save it

  # First line 20 at 8.00, second layer 50 at 9.00,
  # sale 1 takes 4 (32.00) and sale 2 takes 3 (24.00), both from the first line.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Sugar" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Sugar" is available
    And the location product "{{locationProductId:Sugar}}" is priced at "15.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                     | quantity | unit cost |
      | {{locationProductId:Sugar}} | 20       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost | line  |
      | {{purchaseLineId:Sugar}} | 20       | 8.00      | Sugar |
    And stock of "{{locationProductId:Sugar}}" is delivered by "{{supplierId:Acme Supplies}}" in layers:
      | quantity | unit cost |
      | 50       | 9.00      |
    And a sale session for "{{customerId:Abel Mutua}}" has "4" of "{{locationProductId:Sugar}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Abel Mutua}}" has "3" of "{{locationProductId:Sugar}}"
    And the sale session is confirmed
    And the location product named "Sugar" should have "63" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {"storageBatchSize": 20, "storageQuantityRemaining": 13, "costRemaining": 104.00},
        {"storageBatchSize": 50, "storageQuantityRemaining": 50, "costRemaining": 450.00}
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 20, "storageRemainingQuantity": 20,
          "movedCost": 160.00
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 50, "storageRemainingQuantity": 70,
          "movedCost": 450.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}",
          "detailReference": "{{saleLineReference->0}}", "storageMovedQuantity": 4,
          "storageRemainingQuantity": 66, "movedCost": 32.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "detailReference": "{{saleLineReference->1}}", "storageMovedQuantity": 3,
          "storageRemainingQuantity": 63, "movedCost": 24.00
        }
      ]
      """

  Scenario: A cheaper price lowers both sales' cost, raises profit and gives back inventory and cost of goods sold
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Supplier credited the price"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "transactions": [
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "effect": "^Cost of goods sold goes from KES 32\\.00 to KES 24\\.00 .*$",
            "netProfitChange": 8.00
          },
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "effect": "^Cost of goods sold goes from KES 24\\.00 to KES 18\\.00 .*$",
            "netProfitChange": 6.00
          }
        ]
      }
      """
    And response contains details:
      """json
      {
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 40.00},
              {"accountText": "Inventory (decreases)", "credit": 40.00}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 14.00},
              {"accountText": "Cost of Goods Sold (decreases)", "credit": 14.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And the location product named "Sugar" should have "63" on hand

  Scenario Outline: The second sale's cost explains whether this delivery covers all, some or none of what it took
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar}}",
        "userProvidedQuantityDelivered": <quantity>,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "transactions": [
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "effect": "<secondSaleEffect>"}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database

    Examples:
      | quantity | secondSaleEffect                                                                                                                                                                                                                  |
      | 20       | Cost of goods sold goes from KES 24.00 to KES 30.00 for the 3 Pieces taken from this delivery. All of it is priced at this delivery's revised cost.                                                                               |
      | 6        | Cost of goods sold goes from KES 24.00 to KES 29.00 for the 3 Pieces taken from this delivery. This delivery covers only 2 Pieces of it at its revised cost; the other 1 Piece is priced from other deliveries at their own cost. |
      | 4        | Cost of goods sold goes from KES 24.00 to KES 27.00 for the 3 Pieces taken from this delivery. This delivery has none of it left, so all of it is priced from other deliveries at their own cost.                                 |

  Scenario: Repeating the line as it is affects nothing and has no ledger entries
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Checked, nothing to change"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {"blocksSave": false, "blocksSaveCount": 0, "warningCount": 0, "transactions": [], "ledgerEntries": []}
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist

  Scenario: Removing the line moves both sales onto the second delivery's dearer cost
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar}}",
        "userProvidedQuantityDelivered": 0,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Never arrived"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "transactions": [
          {"documentReference": "{{saleReference->0}}/{{saleLineReference->0}}", "netProfitChange": -4.00},
          {"documentReference": "{{saleReference->1}}/{{saleLineReference->1}}", "netProfitChange": -3.00}
        ]
      }
      """
    And response contains details:
      """json
      {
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
              {"accountText": "Cost of Goods Sold (increases)", "debit": 7.00},
              {"accountText": "Inventory (decreases)", "credit": 7.00}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Sugar" should have "63" on hand
