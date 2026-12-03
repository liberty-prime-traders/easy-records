@consumes-from-kafka
Feature: Previewing a revision and revising to the same total of declared opening stock
  As a manager
  I want a preview to show the change in the units I typed and an unchanged total to post nothing
  So that a preview never writes and a revision that keeps the stock's worth leaves the ledger alone


  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap is counted in its base unit, the Carton.
  # Storage is in Pieces. A total is quantity x pieces per quantity unit x unit cost / pieces per cost unit, to the cent.
  # Declared: 2 Cartons at 120.00 a Carton is 48 Pieces worth 240.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-ct}}" exists
    And the location product named "Bar soap" is available
    And a unit group named "Liquids" with base unit "Litre" coded "lq-l" exists
    And opening stock is declared:
      | product                        | quantity | unit                | unit cost | cost unit           |
      | {{locationProductId:Bar soap}} | 2        | {{unitValue:cg-ct}} | 120.00    | {{unitValue:cg-ct}} |
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"
    And the location product named "Bar soap" should show "2 Cartons" on hand
    And the account "001.001.003" balance should be "240.00"

  Scenario Outline: A preview states the change in the units it was typed in and writes nothing
    When I POST to /secured/opening-stock/revisions/preview with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": <new quantity>,
        "quantityUnitId": "{{unitValue:<new unit>}}",
        "unitCost": <new cost>,
        "costUnitId": "{{unitValue:<new cost unit>}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "changeSummary": "2 Cartons at KES 120.00 becomes <summary>.",
        "blocksSave": false,
        "transactions": []
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "status": "ACTIVE",
          "storageBatchSize": 48, "storageQuantityRemaining": 48, "batchCost": 240.00, "costRemaining": 240.00
        }
      ]
      """
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"
    And no "OPENING_STOCK_REVISION" ledger group should exist

    Examples:
      | new quantity | new unit | new cost | new cost unit | summary                    |
      | 3            | cg-ct    | 120.00   | cg-ct         | 3 Cartons at KES 120.00    |
      | 1            | cg-ct    | 120.00   | cg-ct         | 1 Carton at KES 120.00     |
      | 11           | cg-pk    | 20.00    | cg-pk         | 11 Packs at KES 20.00      |
      | 50           | cg-pc    | 5.00     | cg-pc         | 50 Pieces at KES 5.00      |
      | 50           | cg-pc    | 120.00   | cg-ct         | 50 Pieces at KES 5.00      |
      | 7            | cg-pk    | 5.00     | cg-pc         | 7 Packs at KES 30.00       |
      | 7            | cg-pc    | 100.00   | cg-ct         | 7 Pieces at KES 4.17       |
      | 2.5          | cg-ct    | 120.00   | cg-ct         | 2.5 Cartons at KES 120.00  |

  Scenario Outline: A revision that leaves the opening stock worth the same replaces the layer and posts nothing
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": <new quantity>,
        "quantityUnitId": "{{unitValue:<new unit>}}",
        "unitCost": <new cost>,
        "costUnitId": "{{unitValue:<new cost unit>}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{openingStockId}}", "referenceNumber": "{{openingStockReference}}",
        "breakdown": "<new breakdown>", "totalCost": 240.00
      }
      """
    And the location product named "Bar soap" should show "<new breakdown>" as its opening stock costing "240.00"
    And the location product named "Bar soap" should show "<new breakdown>" on hand
    And the reference of the only stock revision is remembered
    And StockRevision table should contain exactly these records:
      """json
      [
        {
          "sourceType": "OPENING_STOCK", "sourceReferenceNumber": "{{openingStockReference}}",
          "reason": "Recounted", "referenceNumber": "{{stockRevisionReference}}"
        }
      ]
      """
    And OpeningStock should exist in database with id {{openingStockId}} and options:
      """json
      {"userProvidedQuantity": 2, "totalCost": 240.00}
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "REPLACED",
          "storageBatchSize": 48, "storageQuantityRemaining": 0, "batchCost": 240.00,
          "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": <new storage>, "storageQuantityRemaining": <new storage>, "batchCost": 240.00,
          "costRemaining": 240.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "storageMovedQuantity": 48, "movedCost": 240.00
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 48, "movedCost": 240.00,
          "context": "^Drained by stock revision {{stockRevisionReference}}, which revised .*$",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": <new storage>, "movedCost": 240.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And no "OPENING_STOCK_REVISION" ledger group should exist
    And the account "001.001.003" balance should be "240.00"
    And the account "003.004" balance should be "240.00"

    Examples:
      | new quantity | new unit | new cost | new cost unit | new storage | new breakdown |
      | 48           | cg-pc    | 5.00     | cg-pc         | 48          | 2 Cartons     |
      | 8            | cg-pk    | 30.00    | cg-pk         | 48          | 2 Cartons     |
      | 1            | cg-ct    | 240.00   | cg-ct         | 24          | 1 Carton      |
