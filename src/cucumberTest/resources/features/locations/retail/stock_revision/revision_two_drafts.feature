@consumes-from-kafka
Feature: Revising a delivery line while two draft sales hold its stock
  As a manager
  I want the drafts to be named together when a revision would leave them short
  And a revision that leaves exactly what they hold to be saved
  So that no saved draft promises stock the corrected line cannot provide

  # One layer: 10 at 5.00. Draft 1 holds 4 and draft 2 holds 3, so 7 are held.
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
      | {{locationProductId:Milk}} | 10       | 5.00      |
    And a delivery is recorded on the purchase with lines:
      | product                 | quantity | unit cost | line |
      | {{purchaseLineId:Milk}} | 10       | 5.00      | Milk |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}", "saleLineId": "{{saleLineId->0}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 4
        },
        {
          "saleId": "{{saleId->1}}", "saleLineId": "{{saleLineId->1}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 3
        }
      ]
      """

  Scenario: The preview names both drafts in one paragraph and the save is refused naming each, with nothing written
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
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
            "documentReference": "{{saleReference->0}} (draft)",
            "description": "Draft sale holding 4 Pieces of Milk.",
            "effect": "After your change only 6 Pieces would be left in stock, but the draft sales hold 7 Pieces between them."
          },
          {
            "severity": "BLOCKS_SAVE",
            "documentReference": "{{saleReference->1}} (draft)",
            "description": "Draft sale holding 3 Pieces of Milk.",
            "effect": "After your change only 6 Pieces would be left in stock, but the draft sales hold 7 Pieces between them."
          }
        ],
        "guidance": [
          {
            "segments": [
              {"text": "Draft sales ", "emphasis": false},
              {"text": "{{saleReference->0}} (draft)", "emphasis": true},
              {"text": ", ", "emphasis": false},
              {"text": "{{saleReference->1}} (draft)", "emphasis": true},
              {"text": " hold ", "emphasis": false},
              {"text": "7 Pieces", "emphasis": true},
              {"text": " of Milk between them, but your change would ", "emphasis": false},
              {"text": "leave only ", "emphasis": false},
              {"text": "6 Pieces", "emphasis": true},
              {
                "text": " in stock. Nothing has been sold on them yet. Reduce or remove the product on ",
                "emphasis": false
              },
              {
                "text": "those drafts, or check that the quantity you are updating on this delivery is right.",
                "emphasis": false
              }
            ]
          }
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 0 records in database
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 6,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 2 things need fixing."
    And response contains details with exact lists in order:
      """json
      {
        "body": [
          {"documentReference": "{{saleReference->0}} (draft)", "description": "Draft sale holding 4 Pieces of Milk."},
          {"documentReference": "{{saleReference->1}} (draft)", "description": "Draft sale holding 3 Pieces of Milk."}
        ]
      }
      """
    And StockRevision table should have exactly 0 records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}", "saleLineId": "{{saleLineId->0}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 4
        },
        {
          "saleId": "{{saleId->1}}", "saleLineId": "{{saleLineId->1}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 3
        }
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [{"status": "ACTIVE", "storageBatchSize": 10, "storageQuantityRemaining": 10, "costRemaining": 50.00}]
      """
    And StockMovement table should have exactly 1 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And the location product named "Milk" should have "10" on hand

  Scenario: A revision that leaves exactly what the two drafts hold is saved and the drafts keep their reservations
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Milk}}",
        "userProvidedQuantityDelivered": 7,
        "unitId": "{{unitValue}}",
        "unitCost": 5.00,
        "reason": "Short delivery"
      }
      """
    Then the response status should be 200
    And the ledger entries of the only "PURCHASE_DELIVERY_REVISION" group should be exactly:
      | account     | name           | type   | amount |
      | 002.001.001 | Trade Payables | debit  | 15.00  |
      | 001.001.003 | Inventory      | credit | 15.00  |
    And the reference of the only stock revision is remembered
    And StockRevision table should have exactly 1 records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}", "saleLineId": "{{saleLineId->0}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 4
        },
        {
          "saleId": "{{saleId->1}}", "saleLineId": "{{saleLineId->1}}",
          "locationProductId": "{{locationProductId:Milk}}", "storageQuantityReserved": 3
        }
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {"status": "REPLACED", "storageBatchSize": 10, "storageQuantityRemaining": 0, "costRemaining": 0.00},
        {
          "status": "ACTIVE", "storageBatchSize": 7, "storageQuantityRemaining": 7,
          "batchCost": 35.00, "costRemaining": 35.00, "unitCost": 5
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 10, "movedCost": 50.00},
        {
          "movementType": "STOCK_REVISION_ZEROING", "storageMovedQuantity": 10, "movedCost": 50.00,
          "stockRevisionReference": "{{stockRevisionReference}}"
        },
        {
          "movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 7, "movedCost": 35.00,
          "context": "Replacement from stock revision {{stockRevisionReference}}"
        }
      ]
      """
    And the location product named "Milk" should have "7" on hand
    And the account balances should be:
      | account     | name             | balance |
      | 001.001.003 | Inventory        | 35.00   |
      | 001.001     | Current Assets   | 35.00   |
      | 001         | Assets           | 35.00   |
      | 002.001.001 | Trade Payables   | 35.00   |
      | 002.001     | Accounts Payable | 35.00   |
      | 002         | Liabilities      | 35.00   |
    And no other account should have a balance
    And every parent account should equal the sum of its children
