@consumes-from-kafka
Feature: Revising a delivery line whose stock three sales already used up
  As a manager
  I want a revision that would leave sales without stock to be blocked and explained
  And a revision that still covers every sale to restate them exactly
  So that the stock records never claim more than was received

  # Only one layer: 10 at 8.00, all of it sold. Sale 1 took 4 (32.00), sale 2 took 3 (24.00), sale 3 took 3 (24.00).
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
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the location product named "Milk" should have "0" on hand

  Scenario: The preview blocks the save, names the two sales that cannot be covered and explains why, and writes nothing
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 2,
        "warningCount": 0,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->1}}",
            "description": "Sale that took 3 Pieces of Milk from this delivery.",
            "effect": "After your change only 2 Pieces of it could be covered."
          },
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->2}}",
            "description": "Sale that took 3 Pieces of Milk from this delivery.",
            "effect": "After your change none of it could be covered."
          }
        ],
        "guidance": [
          {
            "segments": [
              {"text": "{{saleReference->1}}", "emphasis": true},
              {"text": ", ", "emphasis": false},
              {"text": "{{saleReference->2}}", "emphasis": true},
              {"text": " cannot be fully covered. Together, the records that drew from this delivery ", "emphasis": false},
              {"text": "took ", "emphasis": false},
              {"text": "10 Pieces", "emphasis": true},
              {"text": ", and your change leaves ", "emphasis": false},
              {"text": "6 Pieces", "emphasis": true},
              {"text": ".", "emphasis": false}
            ]
          },
          {"segments": [{"text": "Check which of these is true:"}]},
          {
            "segments": [
              {"text": "• You received more than you have entered: check the delivery note and enter the real quantity."}
            ]
          },
          {
            "segments": [
              {"text": "• One of these sales was recorded incorrectly: correct or void it first, then come back to this change."}
            ]
          },
          {
            "segments": [
              {
                "text": "• There was stock that came from another delivery that was never recorded: record that delivery first so it can cover the stranded sales."
              }
            ]
          }
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And StockEntry table should contain exactly these records:
      """json
      [{"status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00}]
      """
    And StockMovement table should have exactly 4 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"}
      ]
      """
    And the location product named "Milk" should have "0" on hand

  Scenario: Removing the delivery completely adds the paragraph about voiding the sales first
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 0,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "The delivery never arrived"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 3,
        "guidance": [
          {
            "segments": [
              {"text": "{{saleReference->0}}", "emphasis": true},
              {"text": ", ", "emphasis": false},
              {"text": "{{saleReference->1}}", "emphasis": true},
              {"text": ", ", "emphasis": false},
              {"text": "{{saleReference->2}}", "emphasis": true},
              {"text": " cannot be fully covered. Together, the records that drew from this delivery ", "emphasis": false},
              {"text": "took ", "emphasis": false},
              {"text": "10 Pieces", "emphasis": true},
              {"text": ", and your change leaves ", "emphasis": false},
              {"text": "0 Pieces", "emphasis": true},
              {"text": ".", "emphasis": false}
            ]
          },
          {"segments": [{"text": "Check which of these is true:"}]},
          {"segments": [{"text": "• You received more than you have entered: check the delivery note and enter the real quantity."}]},
          {"segments": [{"text": "• One of these sales was recorded incorrectly: correct or void it first, then come back to this change."}]},
          {"segments": [{"text": "• There was stock that came from another delivery that was never recorded: record that delivery first so it can cover the stranded sales."}]},
          {"segments": [{"text": "If this delivery never happened, the sales above must be voided first."}]}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database

  Scenario: Saving the same revision is refused with the same two sales and writes nothing
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 10.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 2 things need fixing."
    And response contains details with exact lists in order:
      """json
      {
        "body": [
          {
            "documentReference": "{{saleReference->1}}",
            "description": "Sale that took 3 Pieces of Milk from this delivery.",
            "effect": "After your change only 2 Pieces of it could be covered."
          },
          {
            "documentReference": "{{saleReference->2}}",
            "description": "Sale that took 3 Pieces of Milk from this delivery.",
            "effect": "After your change none of it could be covered."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 80.00, "costRemaining": 0.00
        }
      ]
      """
    And StockMovement table should have exactly 4 records in database
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"}
      ]
      """
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And the location product named "Milk" should have "0" on hand

  Scenario: A dearer cost on the same quantity covers every sale exactly and restates all three
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": false,
        "blocksSaveCount": 0,
        "guidance": [],
        "transactions": [
          {
            "severity": "NOTE", "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "netProfitChange": -4.00
          },
          {
            "severity": "NOTE", "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "netProfitChange": -3.00
          },
          {
            "severity": "NOTE", "documentReference": "{{saleReference->2}}/{{saleLineReference->2}}",
            "netProfitChange": -3.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "lines": [
              {"accountText": "Inventory (increases)", "debit": 10.00, "balanceEffect": "ADDS"},
              {"accountText": "Trade Payables (increases)", "credit": 10.00, "balanceEffect": "SUBTRACTS"}
            ]
          },
          {
            "source": "Sale cost restatement",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 10.00, "balanceEffect": "SUBTRACTS"},
              {"accountText": "Inventory (decreases)", "credit": 10.00, "balanceEffect": "SUBTRACTS"}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 10,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Supplier corrected the invoice"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": 90.00, "paymentCeiling": 90.00}
      """
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 001.001.003 | Inventory      | debit  | 10.00  |
      | 002.001.001 | Trade Payables | credit | 10.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 10.00  |
      | 001.001.003 | Inventory          | credit | 10.00  |
    And the reference of the only stock revision is remembered
    And StockRevision table should have exactly 1 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {"status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00},
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 90.00, "costRemaining": 0.00, "unitCost": 9
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 80.00,
          "stockRevisionReference": null
        },
        {"movementType": "SALE", "documentReference": "{{saleReference->0}}", "storageMovedQuantity": 4, "movedCost": 32.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->1}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 32.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 3, "movedCost": 24.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 24.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "storageMovedQuantity": 10, "movedCost": 80.00,
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 90.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}", "storageMovedQuantity": 4,
          "movedCost": 36.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}", "storageMovedQuantity": 3,
          "movedCost": 27.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 3,
          "movedCost": 27.00, "stockRevisionReference": "{{stockRevisionReference}}"
        }
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "REPLACED"},
        {"cogsTotal": 36.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "REPLACED"},
        {"cogsTotal": 27.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "REPLACED"},
        {"cogsTotal": 27.00, "status": "ACTIVE"}
      ]
      """
    And the location product named "Milk" should have "0" on hand
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.002.001 | Trade Receivables   | 100.00  |
      | 001.001.002     | Accounts Receivable | 100.00  |
      | 001.001         | Current Assets      | 100.00  |
      | 001             | Assets              | 100.00  |
      | 002.001.001     | Trade Payables      | 90.00   |
      | 002.001         | Accounts Payable    | 90.00   |
      | 002             | Liabilities         | 90.00   |
      | 004.001.001     | Gross Sales         | 100.00  |
      | 004.001         | Sales Revenue       | 100.00  |
      | 004             | Revenue             | 100.00  |
      | 005.001.001     | Cost of Goods Sold  | 90.00   |
      | 005.001         | Cost of Goods       | 90.00   |
      | 005             | Expenses            | 90.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
