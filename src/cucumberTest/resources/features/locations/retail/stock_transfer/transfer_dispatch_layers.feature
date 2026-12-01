@consumes-from-kafka
Feature: Dispatching a stock transfer takes each product from its oldest layers first, at each layer's own cost
  As a manager
  I want a dispatch to cost each product from the layers it was received in, oldest first
  So that a product received at several prices leaves the source at the cost it actually had

  # Flour (2 layers): 4 at 5.00 and 6 at 6.00. A dispatch of 7 takes 4 at 5.00 and 3 at 6.00 = 38.00.
  # Salt (2 layers): 6 at 4.00 and 6 at 5.00. A dispatch of 8 takes 6 at 4.00 and 2 at 5.00 = 34.00.
  # Oil (3 layers): 3 at 2.00, 4 at 3.00 and 5 at 4.00. A dispatch of 10 takes 3, 4 and 3 = 6.00 + 12.00 + 12.00 = 30.00.
  # Inventory: 148.00 received less 102.00 dispatched leaves 46.00; the in-transit account holds 102.00.
  Background:
    Given a location named "Branch" exists
    And the id of the location named "Branch" is remembered as "branchLocationId"
    And the current location is remembered as "sourceLocationId"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Flour 1kg" exists
    And a product named "Salt 1kg" exists
    And a product named "Oil 1l" exists
    And the catalog of location "Branch" should contain a product matching:
      """json
      {"productName": "Flour 1kg"}
      """
    And a supplier named "Acme Dairy" exists
    And the location product named "Flour 1kg" is available
    And the location product named "Salt 1kg" is available
    And the location product named "Oil 1l" is available
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                         | quantity | unit cost |
      | {{locationProductId:Flour 1kg}} | 50       | 8.00      |
      | {{locationProductId:Salt 1kg}}  | 50       | 8.00      |
      | {{locationProductId:Oil 1l}}    | 50       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                      | quantity | unit cost | line            |
      | {{purchaseLineId:Flour 1kg}} | 4        | 5.00      | Flour layer one |
    And a delivery is recorded on the purchase with lines:
      | product                      | quantity | unit cost | line            |
      | {{purchaseLineId:Flour 1kg}} | 6        | 6.00      | Flour layer two |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | line           |
      | {{purchaseLineId:Salt 1kg}} | 6        | 4.00      | Salt layer one |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | line           |
      | {{purchaseLineId:Salt 1kg}} | 6        | 5.00      | Salt layer two |
    And a delivery is recorded on the purchase with lines:
      | product                   | quantity | unit cost | line            |
      | {{purchaseLineId:Oil 1l}} | 3        | 2.00      | Oil layer one   |
    And a delivery is recorded on the purchase with lines:
      | product                   | quantity | unit cost | line            |
      | {{purchaseLineId:Oil 1l}} | 4        | 3.00      | Oil layer two   |
    And a delivery is recorded on the purchase with lines:
      | product                   | quantity | unit cost | line            |
      | {{purchaseLineId:Oil 1l}} | 5        | 4.00      | Oil layer three |
    And the location product named "Flour 1kg" should have "10" on hand
    And the location product named "Salt 1kg" should have "12" on hand
    And the location product named "Oil 1l" should have "12" on hand
    And I POST to /secured/stock-transfers/draft with payload:
      """json
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Layer dispatch test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I add "{{locationProductId:Flour 1kg}}" to the draft transfer "{{transferReference}}" as line "F" with quantity 7
    And I add "{{locationProductId:Salt 1kg}}" to the draft transfer "{{transferReference}}" as line "S" with quantity 8
    And I add "{{locationProductId:Oil 1l}}" to the draft transfer "{{transferReference}}" as line "O" with quantity 10

  Scenario: A transfer of a two-layer product, a three-layer product and another two-layer product costs each from its layers
    Given the account "001.001.003" balance should be "148"
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 200
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED", "lineCount": 7, "totalDispatchedCost": 102}
      """
    And StockTransferDispatchLine should match example:
      """json
      [
        {"locationProductId": "{{locationProductId:Flour 1kg}}", "storageQuantityDispatched": 4, "costDispatched": 20},
        {"locationProductId": "{{locationProductId:Flour 1kg}}", "storageQuantityDispatched": 3, "costDispatched": 18},
        {"locationProductId": "{{locationProductId:Salt 1kg}}", "storageQuantityDispatched": 6, "costDispatched": 24},
        {"locationProductId": "{{locationProductId:Salt 1kg}}", "storageQuantityDispatched": 2, "costDispatched": 10},
        {"locationProductId": "{{locationProductId:Oil 1l}}", "storageQuantityDispatched": 3, "costDispatched": 6},
        {"locationProductId": "{{locationProductId:Oil 1l}}", "storageQuantityDispatched": 4, "costDispatched": 12},
        {"locationProductId": "{{locationProductId:Oil 1l}}", "storageQuantityDispatched": 3, "costDispatched": 12}
      ]
      """
    And StockTransferDraftLine table should have no records in database
    And the location product named "Flour 1kg" should have "3" on hand
    And the location product named "Salt 1kg" should have "4" on hand
    And the location product named "Oil 1l" should have "2" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Flour 1kg}}",
          "storageBatchSize": 4,
          "storageQuantityRemaining": 0,
          "unitCost": 5,
          "costRemaining": 0
        },
        {
          "locationProductId": "{{locationProductId:Flour 1kg}}",
          "storageBatchSize": 6,
          "storageQuantityRemaining": 3,
          "unitCost": 6,
          "costRemaining": 18
        },
        {
          "locationProductId": "{{locationProductId:Salt 1kg}}",
          "storageBatchSize": 6,
          "storageQuantityRemaining": 0,
          "unitCost": 4,
          "costRemaining": 0
        },
        {
          "locationProductId": "{{locationProductId:Salt 1kg}}",
          "storageBatchSize": 6,
          "storageQuantityRemaining": 4,
          "unitCost": 5,
          "costRemaining": 20
        },
        {
          "locationProductId": "{{locationProductId:Oil 1l}}",
          "storageBatchSize": 3,
          "storageQuantityRemaining": 0,
          "unitCost": 2,
          "costRemaining": 0
        },
        {
          "locationProductId": "{{locationProductId:Oil 1l}}",
          "storageBatchSize": 4,
          "storageQuantityRemaining": 0,
          "unitCost": 3,
          "costRemaining": 0
        },
        {
          "locationProductId": "{{locationProductId:Oil 1l}}",
          "storageBatchSize": 5,
          "storageQuantityRemaining": 2,
          "unitCost": 4,
          "costRemaining": 8
        }
      ]
      """
    And StockMovement should match example:
      """json
      [
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 4,
          "movedCost": 20
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 3,
          "movedCost": 18
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 6,
          "movedCost": 24
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 2,
          "movedCost": 10
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 3,
          "movedCost": 6
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 4,
          "movedCost": 12
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 3,
          "movedCost": 12
        }
      ]
      """
    And LedgerEntryGroup matching criteria is remembered as "dispatchGroup"
      """json
      {"sourceType": "STOCK_TRANSFER_DISPATCH", "sourceReferenceNumber": "{{dispatchReference}}"}
      """
    And LedgerEntry should match example:
      """json
      [
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.006", "entryType": "DEBIT", "amount": 102},
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.003", "entryType": "CREDIT", "amount": 102}
      ]
      """
    And the account "001.001.006" balance should be "102"
    And the account "001.001.003" balance should be "46"
