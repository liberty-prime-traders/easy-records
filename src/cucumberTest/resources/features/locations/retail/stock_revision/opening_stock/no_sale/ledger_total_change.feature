@consumes-from-kafka
Feature: Revising declared opening stock moves its value by the difference, in any unit
  As a manager
  I want to correct declared opening stock whatever unit I counted it in and priced it in
  So that the stock entries, the movements, the breakdown shown and the books all agree with the corrected figures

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
    And opening stock is declared:
      | product                        | quantity | unit                | unit cost | cost unit           |
      | {{locationProductId:Bar soap}} | 2        | {{unitValue:cg-ct}} | 120.00    | {{unitValue:cg-ct}} |
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And the location product named "Bar soap" should show "2 Cartons" as its opening stock costing "240.00"
    And the location product named "Bar soap" should show "2 Cartons" on hand
    And the account "001.001.003" balance should be "240.00"

  Scenario Outline: A dearer opening stock raises Inventory and Opening Balance Equity by the difference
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
        "breakdown": "<new breakdown>", "totalCost": <new total>
      }
      """
    And the location product named "Bar soap" should show "<new breakdown>" as its opening stock costing "<new total>"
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
          "storageBatchSize": <new storage>, "storageQuantityRemaining": <new storage>, "batchCost": <new total>,
          "costRemaining": <new total>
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
          "storageMovedQuantity": <new storage>, "movedCost": <new total>,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount   |
      | 001.001.003 | Inventory              | debit  | <amount> |
      | 003.004     | Opening Balance Equity | credit | <amount> |
    And the account "001.001.003" balance should be "<new total>"
    And the account "003.004" balance should be "<new total>"

    Examples:
      | new quantity | new unit | new cost | new cost unit | new storage | new total | new breakdown       | amount  |
      | 3            | cg-ct    | 120.00   | cg-ct         | 72          | 360.00    | 3 Cartons           | 120.00  |
      | 2            | cg-ct    | 150.00   | cg-ct         | 48          | 300.00    | 2 Cartons           | 60.00   |
      | 50           | cg-pc    | 5.00     | cg-pc         | 50          | 250.00    | 2 Cartons 2 Pieces  | 10.00   |
      | 50           | cg-pc    | 120.00   | cg-ct         | 50          | 250.00    | 2 Cartons 2 Pieces  | 10.00   |
      | 2.5          | cg-ct    | 120.00   | cg-ct         | 60          | 300.00    | 2 Cartons 2 Packs   | 60.00   |
      | 30           | cg-pk    | 8.00     | cg-pc         | 180         | 1440.00   | 7 Cartons 2 Packs   | 1200.00 |

  Scenario Outline: A smaller opening stock value lowers Inventory and Opening Balance Equity by the difference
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
        "breakdown": "<new breakdown>", "totalCost": <new total>
      }
      """
    And the location product named "Bar soap" should show "<new breakdown>" as its opening stock costing "<new total>"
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
          "storageBatchSize": <new storage>, "storageQuantityRemaining": <new storage>, "batchCost": <new total>,
          "costRemaining": <new total>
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
          "storageMovedQuantity": <new storage>, "movedCost": <new total>,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount   |
      | 003.004     | Opening Balance Equity | debit  | <amount> |
      | 001.001.003 | Inventory              | credit | <amount> |
    And the account "001.001.003" balance should be "<new total>"
    And the account "003.004" balance should be "<new total>"

    Examples:
      | new quantity | new unit | new cost | new cost unit | new storage | new total | new breakdown     | amount |
      | 1            | cg-ct    | 120.00   | cg-ct         | 24          | 120.00    | 1 Carton          | 120.00 |
      | 11           | cg-pk    | 20.00    | cg-pk         | 66          | 220.00    | 2 Cartons 3 Packs | 20.00  |
      | 7            | cg-pk    | 5.00     | cg-pc         | 42          | 210.00    | 1 Carton 3 Packs  | 30.00  |
      | 7            | cg-pc    | 100.00   | cg-ct         | 7           | 29.17     | 1 Pack 1 Piece    | 210.83 |
      | 1            | cg-pc    | 1.00     | cg-pc         | 1           | 1.00      | 1 Piece           | 239.00 |
