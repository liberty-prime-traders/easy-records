@consumes-from-kafka
Feature: Dispatching a stock transfer takes its stock, cost and in-transit value out of the source
  As a manager
  I want a dispatch to remove exactly the dispatched stock and move its cost into transit
  So that the source and the in-transit account always agree with the transfer

  # Inventory: 320 delivered at cost less 56 sold at cost leaves 264; the 40.00 dispatch takes it to 224.
  # Rice: 20 at 8.00, sales of 4 and 3 leave 13. A transfer of 5 to Branch leaves 8 at the source once dispatched.
  # The 5 units cost 40.00 (8.00 each), which moves into the in-transit account until the destination receives them.
  Background:
    Given a location named "Branch" exists
    And the id of the location named "Branch" is remembered as "branchLocationId"
    And the current location is remembered as "sourceLocationId"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Rice 1kg" exists
    And a product named "Sugar 1kg" exists
    And the catalog of location "Branch" should contain a product matching:
      """json
      {"productName": "Rice 1kg"}
      """
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Rice 1kg" is available
    And the location product named "Sugar 1kg" is available
    And the location product "{{locationProductId:Rice 1kg}}" is priced at "10.00"
    And an order from "{{supplierId:Acme Dairy}}" with lines:
      | product                         | quantity | unit cost |
      | {{locationProductId:Rice 1kg}}  | 50       | 8.00      |
      | {{locationProductId:Sugar 1kg}} | 50       | 8.00      |
    And a delivery is recorded on the purchase with lines:
      | product                      | quantity | unit cost | line      |
      | {{purchaseLineId:Rice 1kg}}  | 20       | 8.00      | Rice 1kg  |
      | {{purchaseLineId:Sugar 1kg}} | 20       | 8.00      | Sugar 1kg |
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Rice 1kg}}"
    And the sale session is confirmed
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Rice 1kg}}"
    And the sale session is confirmed
    And the location product named "Rice 1kg" should have "13" on hand
    And I POST to /secured/stock-transfers/draft with payload:
      """json
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Dispatch test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Rice 1kg}}", "quantityDispatched": 5}]}
      """
    And the response status should be 200

  Scenario: Dispatching a draft takes its stock, cost and in-transit value out of the source
    Given the account "001.001.003" balance should be "264"
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 200
    And I remember the response field "dispatch.lines[0].dispatchLineReferenceNumber" as "riceDispatchLine"
    And the location product named "Rice 1kg" should have "8" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED", "lineCount": 1, "totalDispatchedCost": 40}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "DISPATCHED"}
      """
    And StockTransferDispatchLine should match example:
      """json
      {
        "referenceNumber": "{{riceDispatchLine}}",
        "wholeLineUserProvidedQuantity": 5,
        "storageQuantityDispatched": 5,
        "unitCost": 8,
        "costDispatched": 40
      }
      """
    And StockTransferDraftLine table should have no records in database
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Rice 1kg}}",
          "storageBatchSize": 20,
          "storageQuantityRemaining": 8,
          "unitCost": 8,
          "costRemaining": 64
        },
        {
          "locationProductId": "{{locationProductId:Sugar 1kg}}",
          "storageBatchSize": 20,
          "storageQuantityRemaining": 20,
          "unitCost": 8,
          "costRemaining": 160
        }
      ]
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 20, "movedCost": 160},
        {"movementType": "PURCHASE_RECEIVED", "storageMovedQuantity": 20, "movedCost": 160},
        {"movementType": "SALE", "storageMovedQuantity": 4, "movedCost": 32},
        {"movementType": "SALE", "storageMovedQuantity": 3, "movedCost": 24},
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "detailReference": "{{riceDispatchLine}}",
          "storageMovedQuantity": 5,
          "movedCost": 40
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
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.006", "entryType": "DEBIT", "amount": 40},
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.003", "entryType": "CREDIT", "amount": 40}
      ]
      """
    And the account "001.001.006" balance should be "40"
    And the account "001.001.003" balance should be "224"

  Scenario: Dispatching a transfer that is already dispatched is refused and takes no stock twice
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 400
    And the response error message should be "Operation only allowed in DRAFT status. Current: DISPATCHED"
    And the location product named "Rice 1kg" should have "8" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED"}
      """

  Scenario: Dispatching more than is on hand is refused and takes no stock
    Given I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 21
    And LocationProduct matching criteria is remembered as "sugarLocationProductReference"
      """json
      {"id": "{{locationProductId:Sugar 1kg}}"}
      """
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 400
    And the response error should contain "Insufficient stock for {{sugarLocationProductReference}} - Dairy - Sugar 1kg."
    And the response error should contain "Available: 20 Pieces, Requested: 21 Pieces"
    And the location product named "Sugar 1kg" should have "20" on hand
    And the location product named "Rice 1kg" should have "13" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}
      """
