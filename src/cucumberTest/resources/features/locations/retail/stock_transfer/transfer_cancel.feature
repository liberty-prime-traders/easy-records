@consumes-from-kafka
Feature: Cancelling a stock transfer after dispatch returns its stock and clears its in-transit value
  As a manager
  I want a cancel after dispatch to put the stock back at the source and reverse the transit posting
  So that a cancelled transfer leaves both the stock and the ledger as they were before the dispatch

  # Inventory: 320 delivered at cost less 56 sold at cost leaves 264; the 40.00 dispatch takes it to 224.
  # Rice: 20 at 8.00, sales of 4 and 3 leave 13. A transfer of 5 to Branch is 8 at the source once dispatched.
  # Cancelling returns the 5 units to 13 and reverses the 40.00 that was in transit.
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
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Cancel test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Rice 1kg}}", "quantityDispatched": 5}]}
      """
    And the response status should be 200

  Scenario: Cancelling a dispatched transfer returns the stock and clears the in-transit value
    Given the account "001.001.003" balance should be "264"
    And I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And I remember the response field "dispatch.lines[0].dispatchLineReferenceNumber" as "riceDispatchLine"
    And the location product named "Rice 1kg" should have "8" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED"}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "DISPATCHED"}
      """
    And the account "001.001.006" balance should be "40"
    And the account "001.001.003" balance should be "224"
    When I POST to /secured/stock-transfers/{{transferReference}}/cancel
    Then the response status should be 200
    And the location product named "Rice 1kg" should have "13" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "CANCELLED"}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "CANCELLED"}
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Rice 1kg}}",
          "storageBatchSize": 20,
          "storageQuantityRemaining": 13,
          "unitCost": 8,
          "costRemaining": 104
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
        },
        {"movementType": "TRANSFER_CANCELLED", "storageMovedQuantity": 5, "movedCost": 40}
      ]
      """
    And LedgerEntryGroup matching criteria is remembered as "cancelGroup"
      """json
      {"sourceType": "STOCK_TRANSFER_CANCEL", "sourceReferenceNumber": "{{dispatchReference}}"}
      """
    And LedgerEntry should match example:
      """json
      [
        {"groupReferenceNumber": "{{cancelGroup}}", "accountCode": "001.001.003", "entryType": "DEBIT", "amount": 40},
        {"groupReferenceNumber": "{{cancelGroup}}", "accountCode": "001.001.006", "entryType": "CREDIT", "amount": 40}
      ]
      """
    And the account "001.001.006" balance should be "0"
    And the account "001.001.003" balance should be "264"

  Scenario: Cancelling a completed transfer is refused and both locations keep their stock
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And the transfer "{{transferReference}}" is received at the location "{{branchLocationId}}"
    When I POST to /secured/stock-transfers/{{transferReference}}/cancel
    Then the response status should be 400
    And the response error message should be "Cannot cancel a transfer in status COMPLETED"
    And the location product named "Rice 1kg" should have "8" on hand
    And the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "COMPLETED"}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "COMPLETED"}
      """
    And the account "001.001.006" balance should be "0"

  Scenario: Cancelling a draft transfer marks the order CANCELLED
    When I POST to /secured/stock-transfers/{{transferReference}}/cancel
    Then the response status should be 200
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "CANCELLED"}
      """

  Scenario: Cancelling a transfer that is already cancelled is refused and stays cancelled
    Given I POST to /secured/stock-transfers/{{transferReference}}/cancel
    And the response status should be 200
    When I POST to /secured/stock-transfers/{{transferReference}}/cancel
    Then the response status should be 400
    And the response error message should be "Cannot cancel a transfer in status CANCELLED"
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "CANCELLED"}
      """
