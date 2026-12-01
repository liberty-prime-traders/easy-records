@consumes-from-kafka
Feature: Receiving a dispatched stock transfer credits the destination and clears the in-transit value
  As a manager
  I want completing a transfer to add the stock at the destination and release its cost from transit
  So that the destination holds the stock and the in-transit account returns to zero

  # Inventory: 320 delivered at cost less 56 sold at cost leaves 264; the 40.00 dispatch takes it to 224.
  # Rice: 20 at 8.00, sales of 4 and 3 leave 13. A transfer of 5 to Branch leaves 8 at the source once dispatched.
  # The 5 units cost 40.00. Dispatch moves it into transit, and receipt moves it out of transit into Branch's inventory.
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
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Receipt test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Rice 1kg}}", "quantityDispatched": 5}]}
      """
    And the response status should be 200

  Scenario: Confirming and completing a dispatched transfer credits the destination and clears the in-transit value
    Given the account "001.001.003" balance should be "264"
    And I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And I remember the response field "dispatch.lines[0].dispatchLineReferenceNumber" as "riceDispatchLine"
    And the account "001.001.006" balance should be "40"
    And the account "001.001.003" balance should be "224"
    When requests and database checks run at the location "{{branchLocationId}}"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{riceDispatchLine}}
    Then the response status should be 200
    And I remember the response field "receipt.referenceNumber" as "receiptReference"
    When I POST to /secured/stock-transfers/{{receiptReference}}/complete
    Then the response status should be 200
    When requests and database checks run at the location "{{sourceLocationId}}"
    Then the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
    And the location product named "Rice 1kg" should have "8" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "COMPLETED", "lineCount": 1, "totalDispatchedCost": 40}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "COMPLETED"}
      """
    When I GET from /secured/stock-transfers/{{transferReference}}
    Then the response status should be 200
    And I remember the response field "receipt.referenceNumber" as "receiptReference"
    And response contains details:
      """json
      {"summary": {"status": "COMPLETED"}, "perspective": "OUTGOING", "receipt": {"status": "COMPLETED"}}
      """
    When requests and database checks run at the location "{{branchLocationId}}"
    And I GET from /secured/stock-transfers/{{transferReference}}
    Then the response status should be 200
    And response contains details:
      """json
      {"summary": {"status": "COMPLETED"}, "perspective": "INCOMING", "receipt": {"status": "COMPLETED"}}
      """
    And StockTransferReceipt should match example:
      """json
      {"referenceNumber": "{{receiptReference}}", "status": "COMPLETED"}
      """
    And StockTransferReceiptLine should match example:
      """json
      {"stockTransferDispatchLineRef": "{{riceDispatchLine}}", "storageQuantityReceived": 5}
      """
    And StockMovement table should contain exactly these records:
      """json
      [
        {
          "movementType": "TRANSFER_IN",
          "documentReference": "{{dispatchReference}}",
          "detailReference": "{{riceDispatchLine}}",
          "storageMovedQuantity": 5,
          "movedCost": 40
        }
      ]
      """
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "storageBatchSize": 5,
          "storageQuantityRemaining": 5,
          "unitCost": 8,
          "batchCost": 40,
          "costRemaining": 40
        }
      ]
      """
    And LedgerEntryGroup matching criteria is remembered as "receiptGroup"
      """json
      {"sourceType": "STOCK_TRANSFER_RECEIPT", "sourceReferenceNumber": "{{dispatchReference}}"}
      """
    And LedgerEntry should match example:
      """json
      [
        {"groupReferenceNumber": "{{receiptGroup}}", "accountCode": "001.001.003", "entryType": "DEBIT", "amount": 40},
        {"groupReferenceNumber": "{{receiptGroup}}", "accountCode": "001.001.006", "entryType": "CREDIT", "amount": 40}
      ]
      """
    And the account "001.001.006" balance should be "0"
    And the account "001.001.003" balance should be "264"
    When requests and database checks run at the location "{{sourceLocationId}}"
    Then StockMovement table should contain exactly these records:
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

  Scenario: Confirming a line on a transfer that is still a draft is refused and writes nothing
    Given I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 2
    When I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{stockTransferLineReference:S1}}
    Then the response status should be 400
    And the response error message should be "Can only confirm lines on a DISPATCHED transfer. Current: DRAFT"
    And the location product named "Rice 1kg" should have "13" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}
      """
    And StockTransferReceipt table should have no records in database
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "DRAFT"}
      """

  Scenario: Unconfirming a line removes its receipt line and the transfer stays dispatched
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And I remember the response field "dispatch.lines[0].dispatchLineReferenceNumber" as "riceDispatchLine"
    And requests and database checks run at the location "{{branchLocationId}}"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{riceDispatchLine}}
    And the response status should be 200
    When I DELETE from /secured/stock-transfers/{{transferReference}}/lines/unconfirm/{{riceDispatchLine}}
    Then the response status should be 200
    And StockTransferReceiptLine table should have no records in database
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED"}
      """
    When requests and database checks run at the location "{{sourceLocationId}}"

  Scenario: Unconfirming a line after the receipt is completed is refused and the receipt line stays
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And I remember the response field "dispatch.lines[0].dispatchLineReferenceNumber" as "riceDispatchLine"
    And requests and database checks run at the location "{{branchLocationId}}"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{riceDispatchLine}}
    And the response status should be 200
    And I remember the response field "receipt.referenceNumber" as "receiptReference"
    And I POST to /secured/stock-transfers/{{receiptReference}}/complete
    And the response status should be 200
    When I DELETE from /secured/stock-transfers/{{transferReference}}/lines/unconfirm/{{riceDispatchLine}}
    Then the response status should be 400
    And the response error message should be "Cannot unconfirm lines on a completed receipt"
    And StockTransferReceiptLine table should have exactly 1 records in database
    And the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
    When requests and database checks run at the location "{{sourceLocationId}}"

  Scenario: Each line of a two-line transfer is confirmed and both products are credited at the destination
    Given I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 2
    And I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And StockTransferDispatchLine matching criteria is remembered as "riceDispatchLine"
      """json
      {"locationProductId": "{{locationProductId:Rice 1kg}}"}
      """
    And StockTransferDispatchLine matching criteria is remembered as "sugarDispatchLine"
      """json
      {"locationProductId": "{{locationProductId:Sugar 1kg}}"}
      """
    When requests and database checks run at the location "{{branchLocationId}}"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{riceDispatchLine}}
    And the response status should be 200
    And I POST to /secured/stock-transfers/{{transferReference}}/lines/confirm/{{sugarDispatchLine}}
    And the response status should be 200
    And I remember the response field "receipt.referenceNumber" as "receiptReference"
    When I POST to /secured/stock-transfers/{{receiptReference}}/complete
    Then the response status should be 200
    And StockTransferReceiptLine table should have exactly 2 records in database
    When requests and database checks run at the location "{{sourceLocationId}}"
    Then the location product named "Rice 1kg" should have "8" on hand
    And the location product named "Sugar 1kg" should have "18" on hand
    And the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
    And the location product named "Sugar 1kg" should have "2" on hand at the location "{{branchLocationId}}"
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "COMPLETED", "lineCount": 2}
      """
