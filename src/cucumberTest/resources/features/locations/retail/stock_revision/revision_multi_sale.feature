@consumes-from-kafka
Feature: Revising a delivery line that three sales drew from, across two stock layers
  As a manager
  I want the preview and the saved revision to agree on every sale, stock layer and movement
  So that I can trust the cost restatement before and after I save it

  # Layer A (the line being revised): 10 at 8.00. Layer B: 50 at 9.00.
  # Sale 1 takes 4 from A (32.00). Sale 2 takes 3 from A (24.00). Sale 3 takes 3 from A (24.00) and 2 from B (18.00).
  # Revised to 6 at 10.00: sale 1 draws 4 from the new layer (40.00), sale 2 draws 2 from it (20.00) and 1 from B (9.00),
  # sale 3 redoes only the 3 that sat on A, all from B (27.00). Sale 3 keeps its original 2 from B.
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
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "5" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the location product named "Milk" should have "48" on hand

  Scenario: The preview names each of the three sales, its new cost and its profit, and writes nothing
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
        "changeSummary": "^10 .* at KES 8\\.00 becomes 6 .* at KES 10\\.00\\.$",
        "blocksSave": false,
        "blocksSaveCount": 0,
        "warningCount": 0,
        "guidance": [],
        "transactions": [
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->0}}/{{saleLineReference->0}}",
            "description": "Sale that took 4 Pieces from this delivery.",
            "effect": "Cost of goods sold goes from KES 32.00 to KES 40.00 for the 4 Pieces taken from this delivery. All of it is priced at this delivery's revised cost.",
            "netProfitChange": -8.00
          },
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "description": "Sale that took 3 Pieces from this delivery.",
            "effect": "Cost of goods sold goes from KES 24.00 to KES 29.00 for the 3 Pieces taken from this delivery. This delivery covers only 2 Pieces of it at its revised cost; the other 1 Piece is priced from other deliveries at their own cost.",
            "netProfitChange": -5.00
          },
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->2}}/{{saleLineReference->2}}",
            "description": "Sale that took 3 Pieces from this delivery.",
            "effect": "Cost of goods sold goes from KES 24.00 to KES 27.00 for the 3 Pieces taken from this delivery. This delivery has none of it left, so all of it is priced from other deliveries at their own cost.",
            "netProfitChange": -3.00
          }
        ],
        "ledgerEntries": [
          {
            "source": "Purchase delivery revision",
            "description": "This delivery line used to be worth KES 80.00. It is now worth KES 60.00. The amount we owe Acme Dairy drops by the same amount.",
            "lines": [
              {"accountText": "Trade Payables (decreases)", "debit": 20.00, "balanceEffect": "ADDS"},
              {"accountText": "Inventory (decreases)", "credit": 20.00, "balanceEffect": "SUBTRACTS"}
            ]
          },
          {
            "source": "Sale cost restatement",
            "description": "Cost of goods sold for the sales that took stock from this delivery goes from KES 80.00 to KES 96.00.",
            "lines": [
              {"accountText": "Cost of Goods Sold (increases)", "debit": 16.00, "balanceEffect": "SUBTRACTS"},
              {"accountText": "Inventory (decreases)", "credit": 16.00, "balanceEffect": "SUBTRACTS"}
            ]
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{deliveryReference->0}}", "status": "ACTIVE",
          "storageBatchSize": 10, "storageQuantityRemaining": 0, "batchCost": 80.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 50, "storageQuantityRemaining": 48,
          "batchCost": 450.00, "costRemaining": 432.00, "unitCost": 9
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 80.00},
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 50, "movedCost": 450.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->0}}", "storageMovedQuantity": 4, "movedCost": 32.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->1}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 2, "movedCost": 18.00}
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "ACTIVE"},
        {"cogsTotal": 42.00, "status": "ACTIVE"}
      ]
      """
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And no "SALE_COGS_RESTATEMENT" ledger group should exist
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.003     | Inventory           | 432.00  |
      | 001.001.002.001 | Trade Receivables   | 120.00  |
      | 001.001.002     | Accounts Receivable | 120.00  |
      | 001.001         | Current Assets      | 552.00  |
      | 001             | Assets              | 552.00  |
      | 002.001.001     | Trade Payables      | 530.00  |
      | 002.001         | Accounts Payable    | 530.00  |
      | 002             | Liabilities         | 530.00  |
      | 004.001.001     | Gross Sales         | 120.00  |
      | 004.001         | Sales Revenue       | 120.00  |
      | 004             | Revenue             | 120.00  |
      | 005.001.001     | Cost of Goods Sold  | 98.00   |
      | 005.001         | Cost of Goods       | 98.00   |
      | 005             | Expenses            | 98.00   |
    And no other account should have a balance
    And the location product named "Milk" should have "48" on hand

  Scenario: Saving the revision replaces the layer, puts back and redoes each sale's draw, and restates all three costs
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
    Then the response status should be 200
    And response contains details:
      """json
      {"deliveredTotal": 60.00, "paymentCeiling": 80.00}
      """
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 20.00  |
      | 001.001.003 | Inventory      | credit | 20.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 16.00  |
      | 001.001.003 | Inventory          | credit | 16.00  |
    And the reference of the only stock revision is remembered
    And the location product named "Milk" should have "44" on hand
    And StockRevision table should contain exactly these records:
      """json
      [
        {
          "sourceType": "DELIVERY_LINE", "reason": "Supplier corrected the invoice",
          "referenceNumber": "{{stockRevisionReference}}"
        }
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{deliveryReference->0}}", "status": "REPLACED",
          "storageBatchSize": 10, "storageQuantityRemaining": 0, "batchCost": 80.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 50, "storageQuantityRemaining": 44,
          "batchCost": 450.00, "costRemaining": 396.00, "unitCost": 9
        },
        {
          "documentReference": "{{deliveryReference->0}}", "sourceType": "PURCHASE", "status": "ACTIVE",
          "storageBatchSize": 6, "storageQuantityRemaining": 0, "batchCost": 60.00, "costRemaining": 0.00,
          "unitCost": 10
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 80.00},
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 50, "movedCost": 450.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->0}}", "storageMovedQuantity": 4, "movedCost": 32.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->1}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 3, "movedCost": 24.00},
        {"movementType": "SALE", "documentReference": "{{saleReference->2}}", "storageMovedQuantity": 2, "movedCost": 18.00},
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 32.00,
          "context": "Restored for stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 3, "movedCost": 24.00,
          "context": "Restored for stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 24.00,
          "context": "Restored for stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 10, "movedCost": 80.00,
          "context": "^Drained by stock revision {{stockRevisionReference}}, which revised .*$",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "PURCHASE_RECEIVED", "documentReference": "{{deliveryReference->0}}",
          "storageMovedQuantity": 6, "movedCost": 60.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 40.00,
          "context": "Replayed after stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 2, "movedCost": 20.00,
          "context": "Replayed after stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 1, "movedCost": 9.00,
          "context": "Replayed after stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 27.00,
          "context": "Replayed after stock revision {{stockRevisionReference}}",
          "stockRevisionReference": "{{stockRevisionReference}}"
        }
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 32.00, "status": "REPLACED"},
        {"cogsTotal": 40.00, "status": "ACTIVE"},
        {"cogsTotal": 24.00, "status": "REPLACED"},
        {"cogsTotal": 29.00, "status": "ACTIVE"},
        {"cogsTotal": 42.00, "status": "REPLACED"},
        {"cogsTotal": 45.00, "status": "ACTIVE"}
      ]
      """
    And the subledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | contact                          | payable | receivable | running payable | running receivable |
      | {{supplierReference:Acme Dairy}} | 0.00    | 20.00      | 530.00          | 20.00              |
    And the account balances should be:
      | account         | name                | balance |
      | 001.001.003     | Inventory           | 396.00  |
      | 001.001.002.001 | Trade Receivables   | 120.00  |
      | 001.001.002     | Accounts Receivable | 120.00  |
      | 001.001         | Current Assets      | 516.00  |
      | 001             | Assets              | 516.00  |
      | 002.001.001     | Trade Payables      | 510.00  |
      | 002.001         | Accounts Payable    | 510.00  |
      | 002             | Liabilities         | 510.00  |
      | 004.001.001     | Gross Sales         | 120.00  |
      | 004.001         | Sales Revenue       | 120.00  |
      | 004             | Revenue             | 120.00  |
      | 005.001.001     | Cost of Goods Sold  | 114.00  |
      | 005.001         | Cost of Goods       | 114.00  |
      | 005             | Expenses            | 114.00  |
    And no other account should have a balance
    And every parent account should equal the sum of its children
