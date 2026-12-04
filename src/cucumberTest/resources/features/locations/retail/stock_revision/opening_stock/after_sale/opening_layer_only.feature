@consumes-from-kafka
Feature: Revising opening stock counted in cartons after a carton of it was sold
  As a manager
  I want a corrected quantity, unit or cost to reprice the sale and shrink or grow what is left
  So that the entries, movements, cost of goods sold and every breakdown shown agree in any unit

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap is counted and sold in its base unit, the Carton.
  # Declared: 2 Cartons at 120.00 a Carton is 48 Pieces worth 240.00. One Carton is sold: 24 Pieces costing 120.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cgpc" exists
    And a unit named "Pack" coded "cgpk" equal to 6 of unit "{{unitValue:cgpc}}" exists
    And a unit named "Carton" coded "cgct" equal to 24 of unit "{{unitValue:cgpc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cgct}}" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Bar soap" is available
    And the location product "{{locationProductId:Bar soap}}" is priced at "300.00"
    And opening stock is declared:
      | product                        | quantity | unit               | unit cost | cost unit          |
      | {{locationProductId:Bar soap}} | 2        | {{unitValue:cgct}} | 120.00    | {{unitValue:cgct}} |
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And a sale session for "{{customerId:Mara Traders}}" has "1" of "{{locationProductId:Bar soap}}"
    And the sale session is confirmed
    And the location product named "Bar soap" should show "1 Carton" on hand
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 120.00, "status": "ACTIVE"}]
      """
    And the account "001.001.003" balance should be "120.00"
    And the account "005.001.001" balance should be "120.00"

  Scenario Outline: A revision reprices the carton sold and leaves the rest valued at the new layer's cost
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": <qty>,
        "quantityUnitId": "{{unitValue:<unit>}}",
        "unitCost": <cost>,
        "costUnitId": "{{unitValue:<per>}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{openingStockId}}", "referenceNumber": "{{openingStockReference}}",
        "breakdown": "<opening>", "totalCost": <total>
      }
      """
    And the location product named "Bar soap" should show "<opening>" as its opening stock costing "<total>"
    And the location product named "Bar soap" should show "<on hand>" on hand
    And the reference of the only stock revision is remembered
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "status": "REPLACED", "storageBatchSize": 48, "storageQuantityRemaining": 0,
          "batchCost": 240.00, "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "status": "ACTIVE", "storageBatchSize": <pieces>, "storageQuantityRemaining": <left>,
          "batchCost": <total>, "costRemaining": <worth>
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 48, "movedCost": 240.00},
        {
          "movementType": "SALE", "documentReference": "{{saleReference}}",
          "storageMovedQuantity": 24, "movedCost": 120.00
        },
        {
          "movementType": "REVERSED_BY_REVISION", "documentReference": "{{saleReference}}",
          "storageMovedQuantity": 24, "movedCost": 120.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 48, "movedCost": 240.00
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}", "storageMovedQuantity": <pieces>, "movedCost": <total>,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        },
        {
          "movementType": "SALE", "documentReference": "{{saleReference}}",
          "storageMovedQuantity": 24, "movedCost": <cogs>, "stockRevisionReference": "{{stockRevisionReference}}"
        }
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [
        {"cogsTotal": 120.00, "status": "REPLACED"},
        {"cogsTotal": <cogs>, "status": "ACTIVE"}
      ]
      """
    And the account "001.001.003" balance should be "<worth>"
    And the account "005.001.001" balance should be "<cogs>"
    And the account "003.004" balance should be "<total>"

    Examples: whole units and exact divisions
      | qty | unit | cost   | per  | pieces | total  | cogs   | left | worth  | opening         | on hand   |
      | 2   | cgct | 150.00 | cgct | 48     | 300.00 | 150.00 | 24   | 150.00 | 2 Cartons       | 1 Carton  |
      | 5   | cgpk | 25.00  | cgpk | 30     | 125.00 | 100.00 | 6    | 25.00  | 1 Carton 1 Pack | 1 Pack    |
      | 3   | cgct | 100.00 | cgct | 72     | 300.00 | 100.00 | 48   | 200.00 | 3 Cartons       | 2 Cartons |
      | 48  | cgpc | 150.00 | cgct | 48     | 300.00 | 150.00 | 24   | 150.00 | 2 Cartons       | 1 Carton  |

    Examples: pieces and packs that leave remainders
      | qty | unit | cost | per  | pieces | total  | cogs   | left | worth  | opening                   | on hand          |
      | 60  | cgpc | 4.00 | cgpc | 60     | 240.00 | 96.00  | 36   | 144.00 | 2 Cartons 2 Packs         | 1 Carton 2 Packs |
      | 40  | cgpc | 7.50 | cgpc | 40     | 300.00 | 180.00 | 16   | 120.00 | 1 Carton 2 Packs 4 Pieces | 2 Packs 4 Pieces |

  Scenario: Revising down to exactly the carton that was sold leaves nothing in stock
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 24,
        "quantityUnitId": "{{unitValue:cgpc}}",
        "unitCost": 5.00,
        "costUnitId": "{{unitValue:cgpc}}",
        "reason": "The second carton never arrived"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"id": "{{openingStockId}}", "breakdown": "1 Carton", "totalCost": 120.00}
      """
    And the location product named "Bar soap" should have "0" on hand
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 120.00 |
      | 001.001.003 | Inventory              | credit | 120.00 |
    And the account "001.001.003" balance should be "0.00"
    And the account "005.001.001" balance should be "120.00"
    And the account "003.004" balance should be "120.00"

  Scenario Outline: A quantity below the carton sold is refused, and the shortfall is told in the product's units
    When I POST to /secured/opening-stock/revisions/preview with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": <quantity>,
        "quantityUnitId": "{{unitValue:<unit>}}",
        "unitCost": <cost>,
        "costUnitId": "{{unitValue:<unit>}}",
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
            "documentReference": "{{saleReference}}",
            "description": "Sale that took 1 Carton of Bar soap from this opening stock.",
            "effect": "After your change only <covered> of it could be covered."
          }
        ],
        "guidance": [
          {
            "segments": [
              {"text": "{{saleReference}}", "emphasis": true},
              {
                "text": " cannot be fully covered. Together, the records that drew from this opening stock ",
                "emphasis": false
              },
              {"text": "took ", "emphasis": false},
              {"text": "1 Carton", "emphasis": true},
              {"text": ", and your change leaves ", "emphasis": false},
              {"text": "<covered>", "emphasis": true},
              {"text": ".", "emphasis": false}
            ]
          },
          {"segments": [{"text": "Check which of these is true:"}]},
          {"segments": [{"text": "^• You counted more than you had.*$"}]},
          {"segments": [{"text": "^• One of these sales was recorded incorrectly.*$"}]},
          {"segments": [{"text": "^• There was stock that came in through a delivery that was never recorded.*$"}]}
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 0 records in database
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"
    And the location product named "Bar soap" should show "1 Carton" on hand

    Examples:
      | quantity | unit | cost  | covered          |
      | 12       | cgpc | 5.00  | 2 Packs          |
      | 3        | cgpk | 20.00 | 3 Packs          |
      | 23       | cgpc | 5.00  | 3 Packs 5 Pieces |

  Scenario: Saving a quantity below the carton sold is refused and nothing is written
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 12,
        "quantityUnitId": "{{unitValue:cgpc}}",
        "unitCost": 5.00,
        "costUnitId": "{{unitValue:cgpc}}",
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
            "documentReference": "{{saleReference}}",
            "description": "Sale that took 1 Carton of Bar soap from this opening stock.",
            "effect": "After your change only 2 Packs of it could be covered."
          }
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "status": "ACTIVE",
          "storageBatchSize": 48, "storageQuantityRemaining": 24, "batchCost": 240.00, "costRemaining": 120.00
        }
      ]
      """
    And SaleLineCogs table should contain exactly these records:
      """json
      [{"cogsTotal": 120.00, "status": "ACTIVE"}]
      """
    And no "OPENING_STOCK_REVISION" ledger group should exist
    And the location product named "Bar soap" should show "1 Carton" on hand
