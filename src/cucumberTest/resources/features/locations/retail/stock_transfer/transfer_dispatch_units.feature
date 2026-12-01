@consumes-from-kafka
Feature: Dispatching a line entered in cartons takes the pieces it stands for, costed from each layer
  As a manager
  I want a line entered in cartons to dispatch the pieces it stands for, costed from the layers they came from
  So that a transfer entered in a larger unit leaves the source at the cost of the pieces it took

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. A quantity takes at most 2 decimal places.
  # Bar soap: 20 Pieces at 4.00 and 20 Pieces at 5.00. 1.25 Cartons is 30 Pieces: 20 at 4.00 and 10 at 5.00 = 130.00.
  # Inventory: 180.00 received less 130.00 dispatched leaves 50.00; the in-transit account holds 130.00.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a location named "Branch" exists
    And the id of the location named "Branch" is remembered as "branchLocationId"
    And the current location is remembered as "sourceLocationId"
    And a product named "Bar soap" with base unit "{{unitValue:cg-pc}}" exists
    And the catalog of location "Branch" should contain a product matching:
      """json
      {"productName": "Bar soap"}
      """
    And a supplier named "Acme Supplies" exists
    And the location product named "Bar soap" is available
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                        | quantity | unit cost | unit                |
      | {{locationProductId:Bar soap}} | 40       | 4.00      | {{unitValue:cg-pc}} |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | unit                | line           |
      | {{purchaseLineId:Bar soap}} | 20       | 4.00      | {{unitValue:cg-pc}} | Bar soap early |
    And a delivery is recorded on the purchase with lines:
      | product                     | quantity | unit cost | unit                | line          |
      | {{purchaseLineId:Bar soap}} | 20       | 5.00      | {{unitValue:cg-pc}} | Bar soap late |
    And the location product named "Bar soap" should have "40" on hand
    And I POST to /secured/stock-transfers/draft with payload:
      """json
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Unit dispatch test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I add "{{locationProductId:Bar soap}}" to the draft transfer "{{transferReference}}" as line "BS" with quantity 1

  Scenario: A line of 1.25 cartons dispatches 30 pieces, costed from the two layers they came from
    Given I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {
        "updates": [
          {"lineRef": "{{stockTransferLineReference:BS}}", "quantityDispatched": 1.25, "unitId": "{{unitValue:cg-ct}}"}
        ]
      }
      """
    And the response status should be 200
    And the account "001.001.003" balance should be "180"
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 200
    And StockTransferDispatchLine should match example:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Bar soap}}",
          "wholeLineUserProvidedQuantity": 1.25,
          "unitId": "{{unitValue:cg-ct}}",
          "storageQuantityDispatched": 20,
          "costDispatched": 80
        },
        {
          "locationProductId": "{{locationProductId:Bar soap}}",
          "wholeLineUserProvidedQuantity": 1.25,
          "unitId": "{{unitValue:cg-ct}}",
          "storageQuantityDispatched": 10,
          "costDispatched": 50
        }
      ]
      """
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED", "lineCount": 2, "totalDispatchedCost": 130}
      """
    And the location product named "Bar soap" should have "10" on hand
    And StockEntry table should contain exactly these records:
      """json
      [
        {
          "locationProductId": "{{locationProductId:Bar soap}}",
          "storageBatchSize": 20,
          "storageQuantityRemaining": 0,
          "unitCost": 4,
          "costRemaining": 0
        },
        {
          "locationProductId": "{{locationProductId:Bar soap}}",
          "storageBatchSize": 20,
          "storageQuantityRemaining": 10,
          "unitCost": 5,
          "costRemaining": 50
        }
      ]
      """
    And StockMovement should match example:
      """json
      [
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 20,
          "movedCost": 80
        },
        {
          "movementType": "TRANSFER_OUT",
          "documentReference": "{{dispatchReference}}",
          "storageMovedQuantity": 10,
          "movedCost": 50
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
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.006", "entryType": "DEBIT", "amount": 130},
        {"groupReferenceNumber": "{{dispatchGroup}}", "accountCode": "001.001.003", "entryType": "CREDIT", "amount": 130}
      ]
      """
    And the account "001.001.006" balance should be "130"
    And the account "001.001.003" balance should be "50"

  Scenario: A third decimal place on a carton quantity is refused and the line stays one piece
    When I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {
        "updates": [
          {"lineRef": "{{stockTransferLineReference:BS}}", "quantityDispatched": 1.125, "unitId": "{{unitValue:cg-ct}}"}
        ]
      }
      """
    Then the response status should be 400
    And the response error message should be "Quantity can have at most 2 decimal places"
    And StockTransferDraftLine should match example:
      """json
      {"unitId": "{{unitValue:cg-pc}}", "userProvidedQuantity": 1}
      """
