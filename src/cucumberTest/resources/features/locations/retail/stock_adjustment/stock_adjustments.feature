@consumes-from-kafka
Feature: Adjusting stock
  As a manager
  I want to record stock that came in or went out outside a purchase or a sale
  So that the quantity on hand and the stock value stay true

  # Honey: 20 at 8.00 on hand.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Honey" exists
    And a supplier named "Acme Dairy" exists
    And the location product named "Honey" is available
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                     | quantity | unit cost |
      | {{locationProductId:Honey}} | 50       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                  | quantity | unit cost | line  |
      | {{purchaseLineId:Honey}} | 20       | 8.00      | Honey |
    And the location product named "Honey" should have "20" on hand

  Scenario: Opening stock increases the quantity on hand at the unit cost given
    When I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "OPENING_STOCK",
        "quantity": 5,
        "unitId": "{{unitValue}}",
        "unitCost": 6.00,
        "note": "Counted on opening day"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "category": "OPENING_STOCK",
        "direction": "INCREASE",
        "totalCost": 30.00
      }
      """
    And I remember the response field "referenceNumber" as "adjustmentReference"
    And the location product named "Honey" should have "25" on hand
    And the ledger group for "{{adjustmentReference}}" should have source type "STOCK_ADJUSTMENT"
    And the ledger entries for "{{adjustmentReference}}" should be exactly:
      | account     | name                   | type   | amount |
      | 001.001.003 | Inventory              | debit  | 30.00  |
      | 003.004     | Opening Balance Equity | credit | 30.00  |
    And the ledger entries for "{{adjustmentReference}}" should balance
    And StockAdjustment table should contain exactly these records:
      """json
      [
        {
          "category": "OPENING_STOCK", "direction": "INCREASE", "userProvidedQuantity": 5,
          "totalCost": 30.00, "note": "Counted on opening day"
        }
      ]
      """
    And StockAdjustmentCost table should contain exactly these records:
      """json
      [{"totalCost": 30.00, "status": "ACTIVE"}]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {"storageBatchSize": 20, "storageQuantityRemaining": 20, "unitCost": 8.00, "costRemaining": 160.00},
        {
          "sourceType": "STOCK_ADJUSTMENT", "storageBatchSize": 5, "storageQuantityRemaining": 5,
          "unitCost": 6.00, "batchCost": 30.00, "costRemaining": 30.00
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "documentReference": "{{deliveryReference}}",
          "storageMovedQuantity": 20, "movedCost": 160.00
        },
        {
          "movementType": "STOCK_ADJUSTMENT_INCREASE", "documentReference": "{{adjustmentReference}}",
          "category": "OPENING_STOCK", "note": "Counted on opening day",
          "storageMovedQuantity": 5, "storageRemainingQuantity": 25, "movedCost": 30.00
        }
      ]
      """

  Scenario: A stock increase without a unit cost is refused and stock does not change
    When I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "FREE_GOODS",
        "quantity": 5,
        "unitId": "{{unitValue}}",
        "note": "Supplier sample"
      }
      """
    Then the response status should be 400
    And the response error message should be "Unit cost is required for a stock increase"
    And the location product named "Honey" should have "20" on hand
    And StockAdjustment table should have no records in database
    And StockAdjustmentCost table should have no records in database
    And StockEntry table should contain exactly these records:
      """json
      [{"storageBatchSize": 20, "storageQuantityRemaining": 20, "costRemaining": 160.00}]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "documentReference": "{{deliveryReference}}",
          "storageMovedQuantity": 20, "movedCost": 160.00
        }
      ]
      """
    And no "STOCK_ADJUSTMENT" ledger group should exist

  Scenario: Internal use decreases the quantity on hand
    When I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "INTERNAL_USE",
        "quantity": 2,
        "unitId": "{{unitValue}}",
        "note": "Staff breakfast"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "category": "INTERNAL_USE",
        "direction": "DECREASE",
        "totalCost": 16.00
      }
      """
    And I remember the response field "referenceNumber" as "adjustmentReference"
    And the location product named "Honey" should have "18" on hand
    And the ledger group for "{{adjustmentReference}}" should have source type "STOCK_ADJUSTMENT"
    And the ledger entries for "{{adjustmentReference}}" should be exactly:
      | account     | name                 | type   | amount |
      | 005.015     | Internal Use Expense | debit  | 16.00  |
      | 001.001.003 | Inventory            | credit | 16.00  |
    And the ledger entries for "{{adjustmentReference}}" should balance
    And StockAdjustment table should contain exactly these records:
      """json
      [
        {
          "category": "INTERNAL_USE", "direction": "DECREASE", "userProvidedQuantity": 2,
          "totalCost": 16.00, "note": "Staff breakfast"
        }
      ]
      """
    And StockAdjustmentCost table should contain exactly these records:
      """json
      [{"totalCost": 16.00, "status": "ACTIVE"}]
      """
    And StockEntry table should contain exactly these records:
      """json
      [{"storageBatchSize": 20, "storageQuantityRemaining": 18, "costRemaining": 144.00}]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "PURCHASE_RECEIVED", "documentReference": "{{deliveryReference}}",
          "storageMovedQuantity": 20, "movedCost": 160.00
        },
        {
          "movementType": "STOCK_ADJUSTMENT_DECREASE", "documentReference": "{{adjustmentReference}}",
          "category": "INTERNAL_USE", "note": "Staff breakfast",
          "storageMovedQuantity": 2, "storageRemainingQuantity": 18, "movedCost": 16.00
        }
      ]
      """

  Scenario: Each category lists the directions it allows and what it needs
    When I GET from /secured/stock-adjustments/categories
    Then the response status should be 200
    And response contains details:
      """json
      [
        {
          "category": "INTERNAL_USE",
          "allowedDirections": ["DECREASE"],
          "unitCostDirections": [],
          "requiresReason": false,
          "requiresNote": true
        },
        {
          "category": "OPENING_STOCK",
          "allowedDirections": ["INCREASE"],
          "unitCostDirections": ["INCREASE"],
          "requiresReason": false,
          "requiresNote": true
        },
        {
          "category": "FREE_GOODS",
          "allowedDirections": ["INCREASE"],
          "unitCostDirections": ["INCREASE"],
          "requiresReason": false,
          "requiresNote": true
        },
        {
          "category": "OTHER",
          "allowedDirections": ["INCREASE", "DECREASE"],
          "unitCostDirections": ["INCREASE"],
          "requiresReason": true,
          "requiresNote": false
        }
      ]
      """

  Scenario: Adjustments are found by category
    Given I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "INTERNAL_USE",
        "quantity": 1,
        "unitId": "{{unitValue}}",
        "note": "Tasting"
      }
      """
    And the response status should be 200
    And I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Honey}}",
        "category": "OPENING_STOCK",
        "quantity": 3,
        "unitId": "{{unitValue}}",
        "unitCost": 6.00,
        "note": "Counted on opening day"
      }
      """
    And the response status should be 200
    When I POST to /secured/stock-adjustments/search with payload:
      """json
      {
        "previousCursor": "",
        "requestedSize": 10,
        "parameters": {"adjustedFrom": "{{dayAgo}}", "adjustedBefore": "{{dayAhead}}", "categories": ["INTERNAL_USE"]}
      }
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "contents": [
          {
            "category": "INTERNAL_USE",
            "direction": "DECREASE"
          }
        ],
        "hasMore": false
      }
      """
    And StockAdjustment table should have exactly 2 records in database
