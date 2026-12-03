@consumes-from-kafka
Feature: Revising opening stock whose sales also drew from a later delivery
  As a manager
  I want a corrected opening stock to reprice, spill over or be refused according to what the sales and drafts need
  So that no sale is left uncovered and the cost of goods sold always matches the layers that really supplied it

  # Milk: opening stock 10 at 5.00 (declared first, so it is drawn first), then a delivery of 10 at 8.00.
  # Sale 1 takes 4 (20.00), sale 2 takes 3 (15.00).
  # Sale 3 takes 5: 3 from the opening stock (15.00) and 2 from the delivery (16.00).
  # Cost of goods sold is 66.00, the delivery has 8 left, Inventory is 64.00 and Opening Balance Equity is 50.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And opening stock of "10" is declared for "{{locationProductId:Milk}}" at a unit cost of "5.00"
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 8.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "5" of "{{locationProductId:Milk}}"
    And the sale session is confirmed
    And the location product named "Milk" should have "8" on hand
    And the account "001.001.003" balance should be "64.00"
    And the account "005.001.001" balance should be "66.00"
    And the account "003.004" balance should be "50.00"

  Scenario: A smaller opening stock previews the two sales that spill onto the delivery's dearer layer
    When I POST to /secured/opening-stock/revisions/preview with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 6,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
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
            "documentReference": "{{saleReference->1}}/{{saleLineReference->1}}",
            "description": "Sale that took 3 Pieces from this opening stock.",
            "netProfitChange": -3.00
          },
          {
            "severity": "NOTE",
            "documentReference": "{{saleReference->2}}/{{saleLineReference->2}}",
            "description": "Sale that took 3 Pieces from this opening stock.",
            "netProfitChange": -9.00
          }
        ],
        "ledgerEntries": [
          {"source": "Opening stock revision", "lines": [{"debit": 20.00}, {"credit": 20.00}]},
          {"source": "Sale cost restatement", "lines": [{"debit": 12.00}, {"credit": 12.00}]}
        ]
      }
      """
    And response contains details:
      """json
      {
        "transactions": [
          {
            "effect": "^Cost of goods sold goes from KES 15\\.00 to KES 18\\.00 .*covers only 2 Pieces.*other 1 Piece .*$"
          },
          {
            "effect": "^Cost of goods sold goes from KES 15\\.00 to KES 24\\.00 .*has none of it left.*other stock.*$"
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Milk" should have "8" on hand
    And no "OPENING_STOCK_REVISION" ledger group should exist

  Scenario: Saving the smaller opening stock reverses, drains, replaces and replays in that order
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 6,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"id": "{{openingStockId}}", "breakdown": "6 Pieces", "totalCost": 30.00}
      """
    And the reference of the only stock revision is remembered
    And the location product named "Milk" should have "4" on hand
    And the location product named "Milk" should show "6 Pieces" as its opening stock costing "30.00"
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "REPLACED",
          "storageBatchSize": 10, "storageQuantityRemaining": 0, "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "sourceType": "PURCHASE", "status": "ACTIVE",
          "storageBatchSize": 10, "storageQuantityRemaining": 4, "batchCost": 80.00, "costRemaining": 32.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 6, "storageQuantityRemaining": 0, "batchCost": 30.00, "costRemaining": 0.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 10, "movedCost": 50.00},
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 80.00},
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 20.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 3, "movedCost": 15.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 15.00
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 2, "movedCost": 16.00
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 20.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 3, "movedCost": 15.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 15.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 10, "movedCost": 50.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}", "storageMovedQuantity": 6, "movedCost": 30.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->0}}",
          "storageMovedQuantity": 4, "movedCost": 20.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 2, "movedCost": 10.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->1}}",
          "storageMovedQuantity": 1, "movedCost": 8.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference->2}}",
          "storageMovedQuantity": 3, "movedCost": 24.00, "stockRevisionReference": "{{stockRevisionReference}}"
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 20.00  |
      | 001.001.003 | Inventory              | credit | 20.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 12.00  |
      | 001.001.003 | Inventory          | credit | 12.00  |
    And the account "001.001.003" balance should be "32.00"
    And the account "005.001.001" balance should be "78.00"
    And the account "003.004" balance should be "30.00"

  Scenario: A dearer cost reprices the sale that straddles both layers and leaves Inventory equal to the stock left
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 10,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Supplier invoice found"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "8" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 8,
          "batchCost": 80.00, "costRemaining": 64.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 60.00, "costRemaining": 0.00
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 001.001.003 | Inventory              | debit  | 10.00  |
      | 003.004     | Opening Balance Equity | credit | 10.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 10.00  |
      | 001.001.003 | Inventory          | credit | 10.00  |
    And the account "001.001.003" balance should be "64.00"
    And the account "005.001.001" balance should be "76.00"
    And the account "003.004" balance should be "60.00"

  Scenario: Cutting to exactly what the sales still need is saved and leaves nothing in stock
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 2,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Most of it was damaged"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "0" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 80.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 2, "storageQuantityRemaining": 0,
          "batchCost": 10.00, "costRemaining": 0.00
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 40.00  |
      | 001.001.003 | Inventory              | credit | 40.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 24.00  |
      | 001.001.003 | Inventory          | credit | 24.00  |
    And the account "001.001.003" balance should be "0.00"
    And the account "005.001.001" balance should be "90.00"
    And the account "003.004" balance should be "10.00"

  Scenario: One piece too few is refused naming the sale that could not be covered, and nothing is written
    When I POST to /secured/opening-stock/revisions/preview with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 1,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "blocksSaveCount": 1,
        "transactions": [
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->2}}",
            "description": "Sale that took 3 Pieces of Milk from this opening stock.",
            "effect": "After your change only 2 Pieces of it could be covered."
          }
        ],
        "guidance": [
          {
            "segments": [
              {"text": "{{saleReference->2}}", "emphasis": true},
              {
                "text": " cannot be fully covered. Together, the records that drew from this opening stock ",
                "emphasis": false
              },
              {"text": "took ", "emphasis": false},
              {"text": "10 Pieces", "emphasis": true},
              {"text": ", and your change leaves ", "emphasis": false},
              {"text": "1 Piece", "emphasis": true},
              {"text": ".", "emphasis": false}
            ]
          },
          {"segments": [{"text": "Check which of these is true:"}]},
          {
            "segments": [
              {"text": "• You counted more than you had: check the stock count and enter the real quantity."}
            ]
          },
          {
            "segments": [
              {"text": "^• One of these sales was recorded incorrectly: correct or void it first.*$"}
            ]
          },
          {
            "segments": [
              {"text": "^• There was stock that came in through a delivery that was never recorded.*stranded sales\\.$"}
            ]
          }
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Milk" should have "8" on hand


  Scenario: Saving the one-piece-short revision is refused with the same sale named, and nothing is written
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 1,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{saleReference->2}}",
            "description": "Sale that took 3 Pieces of Milk from this opening stock.",
            "effect": "After your change only 2 Pieces of it could be covered."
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
          "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 8,
          "batchCost": 80.00, "costRemaining": 64.00
        }
      ]
      """
    And no "OPENING_STOCK_REVISION" ledger group should exist
    And the location product named "Milk" should have "8" on hand
    And the account "001.001.003" balance should be "64.00"

  Scenario: A draft sale holding exactly what would be left does not block the revision
    Given a sale session for "{{customerId:Mara Traders}}" has "6" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 8,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "6" on hand
    And StockRevision table should have exactly 1 records in database
    And StockReservation table should contain exactly these records:
      """json
      [{"storageQuantityReserved": 6}]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 10.00  |
      | 001.001.003 | Inventory              | credit | 10.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 6.00   |
      | 001.001.003 | Inventory          | credit | 6.00   |

  Scenario: A draft sale holding one piece more than would be left blocks the revision and names the draft
    Given a sale session for "{{customerId:Mara Traders}}" has "6" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 7,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{saleReference}} (draft)",
            "description": "Draft sale holding 6 Pieces of Milk.",
            "effect": "After your change only 5 Pieces would be left in stock, but the draft sale holds 6 Pieces."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Milk" should have "8" on hand
    And StockReservation table should contain exactly these records:
      """json
      [{"storageQuantityReserved": 6}]
      """

  Scenario: Two people saving the same smaller opening stock at once write it once
    When I POST to /secured/opening-stock/revisions twice at the same time with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 8,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Recounted"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And response contains details:
      """json
      {
        "body": [
          {
            "documentReference": "{{openingStockReference}}",
            "description": "The quantity, unit and cost match the current opening stock.",
            "effect": "There is nothing to revise."
          }
        ]
      }
      """
    And StockRevision table should have exactly 1 records in database
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 10.00  |
      | 001.001.003 | Inventory              | credit | 10.00  |
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 6.00   |
      | 001.001.003 | Inventory          | credit | 6.00   |
    And the location product named "Milk" should have "6" on hand

  Scenario: Voiding the last sale after a dearer cost gives back the restated cost, not the original
    Given I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 10,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Supplier invoice found"
      }
      """
    And the response status should be 200
    And the ledger entries of the only "SALE_COGS_RESTATEMENT" group should be exactly:
      | account     | name               | type   | amount |
      | 005.001.001 | Cost of Goods Sold | debit  | 10.00  |
      | 001.001.003 | Inventory          | credit | 10.00  |
    When the sale is voided with reason "Customer cancelled"
    Then the location product named "Milk" should have "13" on hand
    And the ledger entries of source type "SALE_VOID" for "{{saleReference->2}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 50.00  |
      | 004.001.001     | Gross Sales        | debit  | 50.00  |
      | 001.001.003     | Inventory          | debit  | 34.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 34.00  |
    And the account "005.001.001" balance should be "42.00"
    And the account "001.001.003" balance should be "98.00"

  Scenario: A second revision applies to the replacement layer and the first stays on record
    Given I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 8,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "First recount"
      }
      """
    And the response status should be 200
    And the location product named "Milk" should have "6" on hand
    When I POST to /secured/opening-stock/revisions/preview with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 8,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Second recount"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"changeSummary": "8 Pieces at KES 5.00 becomes 8 Pieces at KES 6.00.", "blocksSave": false}
      """
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 8,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": 6.00,
        "reason": "Second recount"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"id": "{{openingStockId}}", "breakdown": "8 Pieces", "totalCost": 48.00}
      """
    And StockRevision table should contain exactly these records:
      """json
      [
        {"sourceType": "OPENING_STOCK", "sourceReferenceNumber": "{{openingStockReference}}", "reason": "First recount"},
        {"sourceType": "OPENING_STOCK", "sourceReferenceNumber": "{{openingStockReference}}", "reason": "Second recount"}
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0,
          "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 6,
          "batchCost": 80.00, "costRemaining": 48.00
        },
        {
          "status": "REPLACED", "storageBatchSize": 8, "storageQuantityRemaining": 0,
          "batchCost": 40.00, "costRemaining": 0.00
        },
        {
          "status": "ACTIVE", "storageBatchSize": 8, "storageQuantityRemaining": 0,
          "batchCost": 48.00, "costRemaining": 0.00
        }
      ]
      """
    And OpeningStock should exist in database with id {{openingStockId}} and options:
      """json
      {"userProvidedQuantity": 10, "totalCost": 50.00}
      """
    And exactly 2 "OPENING_STOCK_REVISION" ledger groups should have been posted
    And the location product named "Milk" should show "8 Pieces" as its opening stock costing "48.00"
    And the location product named "Milk" should have "6" on hand
    And the account "001.001.003" balance should be "48.00"
    And the account "005.001.001" balance should be "80.00"
    And the account "003.004" balance should be "48.00"
