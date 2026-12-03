@consumes-from-kafka
Feature: Revising opening stock that was declared in any unit lands on the same corrected figures
  As a manager
  I want to correct declared opening stock whatever unit I counted it in and priced it in
  So that the entries, movements, breakdown and books follow the revision, however the original was entered

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap is counted in its base unit, the Carton.
  # Storage is in Pieces. A total is quantity x pieces per quantity unit x unit cost / pieces per cost unit, to the cent.
  # Each scenario declares its own opening stock, then revises it to 1 Carton at 100.00 a Carton: 24 Pieces worth 100.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-ct}}" exists
    And the location product named "Bar soap" is available

  Scenario Outline: Opening stock declared in any unit is revised down to one Carton and reads back in Cartons
    Given opening stock is declared:
      | product                        | quantity | unit                 | unit cost | cost unit                 |
      | {{locationProductId:Bar soap}} | <qty>    | {{unitValue:<unit>}} | <cost>    | {{unitValue:<cost unit>}} |
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"
    And the location product named "Bar soap" should show "<breakdown>" as its opening stock costing "<total>"
    And the location product named "Bar soap" should show "<breakdown>" on hand
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 1,
        "quantityUnitId": "{{unitValue:cg-ct}}",
        "unitCost": 100.00,
        "costUnitId": "{{unitValue:cg-ct}}",
        "reason": "Recounted"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{openingStockId}}", "referenceNumber": "{{openingStockReference}}",
        "breakdown": "1 Carton", "totalCost": 100.00
      }
      """
    And the location product named "Bar soap" should show "1 Carton" as its opening stock costing "100.00"
    And the location product named "Bar soap" should show "1 Carton" on hand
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
      {"userProvidedQuantity": <qty>, "totalCost": <total>}
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "REPLACED",
          "storageBatchSize": <storage>, "storageQuantityRemaining": 0, "batchCost": <total>,
          "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 24, "storageQuantityRemaining": 24, "batchCost": 100.00,
          "costRemaining": 100.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "storageMovedQuantity": <storage>, "movedCost": <total>
        },
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": <storage>, "movedCost": <total>,
          "context": "^Drained by stock revision {{stockRevisionReference}}, which revised .*$",
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 24, "movedCost": 100.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount   |
      | 003.004     | Opening Balance Equity | debit  | <amount> |
      | 001.001.003 | Inventory              | credit | <amount> |
    And the account "001.001.003" balance should be "100.00"
    And the account "003.004" balance should be "100.00"

    Examples:
      | qty | unit  | cost   | cost unit | storage | total  | breakdown          | amount |
      | 2   | cg-ct | 120.00 | cg-ct     | 48      | 240.00 | 2 Cartons          | 140.00 |
      | 3   | cg-pk | 10.00  | cg-pc     | 18      | 180.00 | 3 Packs            | 80.00  |
      | 100 | cg-pc | 2.50   | cg-pc     | 100     | 250.00 | 4 Cartons 4 Pieces | 150.00 |
      | 2.5 | cg-ct | 120.00 | cg-ct     | 60      | 300.00 | 2 Cartons 2 Packs  | 200.00 |
      | 20  | cg-pk | 150.00 | cg-ct     | 120     | 750.00 | 5 Cartons          | 650.00 |
