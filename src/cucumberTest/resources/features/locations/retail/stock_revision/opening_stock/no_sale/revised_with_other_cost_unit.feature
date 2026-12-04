@consumes-from-kafka
Feature: Revising opening stock with a cost unit that does not divide the quantity unit evenly
  As a manager
  I want to price a corrected count in a larger or smaller unit than I counted it in
  So that a cost I cannot divide per counted unit still lands on the right total, rounded once to the cent

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap is counted in its base unit, the Carton.
  # Declared as 2 Cartons at 120.00 a Carton: 48 Pieces worth 240.00. Each row revises it to another count and cost unit.
  # The total is quantity x pieces per quantity unit x unit cost / pieces per cost unit, rounded once.
  # A unit cost converted to the quantity unit first would give 4.17 a Piece, so 5 Pieces would be 20.85 and not 20.83.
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
    And the account "001.001.003" balance should be "240.00"

  Scenario Outline: A cost per <cost unit> on a count of <qty> <unit> is rounded once and moves the books by the difference
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": <qty>,
        "quantityUnitId": "{{unitValue:<unit>}}",
        "unitCost": <cost>,
        "costUnitId": "{{unitValue:<cost unit>}}",
        "reason": "Priced per larger unit"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{openingStockId}}", "referenceNumber": "{{openingStockReference}}",
        "breakdown": "<breakdown>", "totalCost": <total>
      }
      """
    And the location product named "Bar soap" should show "<breakdown>" as its opening stock costing "<total>"
    And the location product named "Bar soap" should show "<breakdown>" on hand
    And the reference of the only stock revision is remembered
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "status": "REPLACED",
          "storageBatchSize": 48, "storageQuantityRemaining": 0, "batchCost": 240.00, "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "status": "ACTIVE", "storageBatchSize": <storage>, "storageQuantityRemaining": <storage>,
          "batchCost": <total>, "costRemaining": <total>
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}", "movedCost": 240.00},
        {"movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}", "movedCost": 240.00},
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}", "storageMovedQuantity": <storage>, "movedCost": <total>
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount   |
      | 003.004     | Opening Balance Equity | debit  | <amount> |
      | 001.001.003 | Inventory              | credit | <amount> |
    And the account "001.001.003" balance should be "<total>"
    And the account "003.004" balance should be "<total>"

    Examples:
      | qty | unit  | cost   | cost unit | storage | total  | breakdown | amount |
      | 5   | cg-pc | 100.00 | cg-ct     | 5       | 20.83  | 5 Pieces  | 219.17 |
      | 1   | cg-ct | 5.00   | cg-pc     | 24      | 120.00 | 1 Carton  | 120.00 |
      | 12  | cg-pc | 1.00   | cg-ct     | 12      | 0.50   | 2 Packs   | 239.50 |
      | 1   | cg-pc | 0.99   | cg-ct     | 1       | 0.04   | 1 Piece   | 239.96 |
