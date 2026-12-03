@consumes-from-kafka
Feature: Revising declared opening stock
  As a manager
  I want to correct the opening stock I declared for a product
  So that the stock on hand, its value and the opening balance equity follow the corrected figures

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And the location product named "Milk" is available
    And opening stock of "10" is declared for "{{locationProductId:Milk}}" at a unit cost of "5.00"
    And the location product named "Milk" should have "10" on hand
    And the ledger group for "{{openingStockReference}}" should have source type "OPENING_STOCK"

  Scenario: A preview shows the ledger effect and writes nothing
    When I POST to /secured/opening-stock/revisions/preview with payload:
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
    And response contains details:
      """json
      {"blocksSave": false, "ledgerEntries": [{"lines": [{"debit": 10.00}, {"credit": 10.00}]}]}
      """
    And StockRevision table should have exactly 0 records in database
    And no "OPENING_STOCK_REVISION" ledger group should exist
    And the location product named "Milk" should have "10" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 10, "storageQuantityRemaining": 10, "batchCost": 50.00, "costRemaining": 50.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 10, "movedCost": 50.00}
      ]
      """

  Scenario: A smaller quantity lowers the stock and the opening stock value, and the declaration itself stays as declared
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
    And response contains details:
      """json
      {
        "id": "{{openingStockId}}", "referenceNumber": "{{openingStockReference}}",
        "breakdown": "8 Pieces", "totalCost": 40.00
      }
      """
    And the location product named "Milk" should have "8" on hand
    And the location product named "Milk" should show "8 Pieces" as its opening stock costing "40.00"
    And StockRevision table should have exactly 1 records in database
    And the reference of the only stock revision is remembered
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "REPLACED",
          "storageBatchSize": 10, "storageQuantityRemaining": 0, "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 8, "storageQuantityRemaining": 8, "batchCost": 40.00, "costRemaining": 40.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 10, "movedCost": 50.00},
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 10, "movedCost": 50.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}", "storageMovedQuantity": 8, "movedCost": 40.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And OpeningStock should exist in database with id {{openingStockId}} and options:
      """json
      {"userProvidedQuantity": 10, "totalCost": 50.00}
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account     | name                   | type   | amount |
      | 003.004     | Opening Balance Equity | debit  | 10.00  |
      | 001.001.003 | Inventory              | credit | 10.00  |
    When I GET from /secured/opening-stock
    Then the response status should be 200
    And response contains details:
      """json
      [
        {"id": "{{openingStockId}}", "breakdown": "8 Pieces", "totalCost": 40.00}
      ]
      """

  Scenario Outline: A changed unit cost moves the stock value and the opening balance equity by the difference
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 10,
        "quantityUnitId": "{{unitValue}}",
        "unitCost": <unit cost>,
        "reason": "Cost corrected"
      }
      """
    Then the response status should be 200
    And the location product named "Milk" should have "10" on hand
    And the reference of the only stock revision is remembered
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "REPLACED",
          "storageBatchSize": 10, "storageQuantityRemaining": 0, "batchCost": 50.00, "costRemaining": 0.00
        },
        {
          "documentReference": "{{openingStockReference}}", "detailReference": "{{stockRevisionReference}}",
          "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 10, "storageQuantityRemaining": 10, "batchCost": <total>, "costRemaining": <total>
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 10, "movedCost": 50.00},
        {
          "movementType": "STOCK_REVISION_ZEROING", "documentReference": "{{stockRevisionReference}}",
          "storageMovedQuantity": 10, "movedCost": 50.00, "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "OPENING_STOCK", "documentReference": "{{openingStockReference}}",
          "detailReference": "{{stockRevisionReference}}", "storageMovedQuantity": 10, "movedCost": <total>,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And the ledger entries of the only "OPENING_STOCK_REVISION" group should be exactly:
      | account          | name           | type   | amount |
      | <debit account>  | <debit name>   | debit  | 10.00  |
      | <credit account> | <credit name>  | credit | 10.00  |

    Examples:
      | unit cost | total | debit account | debit name             | credit account | credit name            |
      | 6.00      | 60.00 | 001.001.003   | Inventory              | 003.004        | Opening Balance Equity |
      | 4.00      | 40.00 | 003.004       | Opening Balance Equity | 001.001.003    | Inventory              |

  Scenario: A revision that changes nothing is refused and nothing is written
    When I POST to /secured/opening-stock/revisions with payload:
      """json
      {
        "openingStockId": "{{openingStockId}}",
        "quantity": 10,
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
    And StockRevision table should have exactly 0 records in database
    And no "OPENING_STOCK_REVISION" ledger group should exist
    And the location product named "Milk" should have "10" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "documentReference": "{{openingStockReference}}", "sourceType": "OPENING_STOCK", "status": "ACTIVE",
          "storageBatchSize": 10, "storageQuantityRemaining": 10, "batchCost": 50.00, "costRemaining": 50.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "OPENING_STOCK", "storageMovedQuantity": 10, "movedCost": 50.00}
      ]
      """
