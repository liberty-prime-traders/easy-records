@consumes-from-kafka
Feature: Revising a delivery line whose stock was sent to another branch
  As a manager
  I want a line with stock already sent to another branch to be refused, and a draft or cancelled transfer to be ignored
  So that a correction never restates stock that now sits in a different location

  # Rice: 20 at 8.00, sales of 4 and 3 (32.00 and 24.00) leave 13. A transfer of 5 to Branch leaves 8 once dispatched.
  Background:
    Given the current location is remembered as "sourceLocationId"
    And a location named "Branch" exists
    And the id of the location named "Branch" is remembered as "branchLocationId"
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
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Transfer test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"
    And I remember the response field "dispatch.referenceNumber" as "dispatchReference"
    And I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Rice 1kg}}", "quantityDispatched": 5}]}
      """
    And the response status should be 200

  Scenario: A draft transfer holds no stock and does not block the revision
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "blocksSave": false,
        "transactions": [
          {"netProfitChange": -4.00},
          {"netProfitChange": -3.00}
        ]
      }
      """
    And the location product named "Rice 1kg" should have "13" on hand

  Scenario: A dispatched transfer blocks every change to the line and nothing else
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the response status should be 200
    And the location product named "Rice 1kg" should have "8" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DISPATCHED"}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "DISPATCHED"}
      """
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "transactions": [
          {
            "documentReference": "{{deliveryLineReference:Rice 1kg}}",
            "description": "Some of this delivery's stock has already been sent to another branch.",
            "effect": "This line cannot be changed."
          }
        ],
        "ledgerEntries": []
      }
      """
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 5,
        "unitId": "{{unitValue}}",
        "unitCost": 8.00,
        "reason": "Any change is refused"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "transactions": [
          {
            "documentReference": "{{deliveryLineReference:Rice 1kg}}",
            "description": "Some of this delivery's stock has already been sent to another branch.",
            "effect": "This line cannot be changed."
          }
        ],
        "ledgerEntries": []
      }
      """
    And StockRevision table should have exactly 0 records in database

  Scenario: Saving a revision of the transferred line is refused and writes nothing
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the location product named "Rice 1kg" should have "8" on hand
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And StockRevision table should have exactly 0 records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And the location product named "Rice 1kg" should have "8" on hand

  Scenario: A transfer of one product does not block the preview of another product on the same delivery
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the location product named "Rice 1kg" should have "8" on hand
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Sugar 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Supplier raised the price"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"blocksSave": false}
      """

  Scenario: Cancelling the dispatched transfer lifts the block
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the location product named "Rice 1kg" should have "8" on hand
    And I POST to /secured/stock-transfers/{{transferReference}}/cancel
    And the response status should be 200
    And the location product named "Rice 1kg" should have "13" on hand
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "CANCELLED"}
      """
    And StockTransferDispatch should match example:
      """json
      {"referenceNumber": "{{dispatchReference}}", "status": "CANCELLED"}
      """
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "blocksSave": false,
        "transactions": [
          {"netProfitChange": -4.00},
          {"netProfitChange": -3.00}
        ]
      }
      """

  Scenario: A transfer already received at the other branch blocks the revision and leaves that branch's stock alone
    Given I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    And the transfer "{{transferReference}}" is received at the location "{{branchLocationId}}"
    And the location product named "Rice 1kg" should have "8" on hand
    And the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "COMPLETED"}
      """
    And requests and database checks run at the location "{{branchLocationId}}"
    And StockTransferReceipt should match example:
      """json
      {"status": "COMPLETED"}
      """
    And requests and database checks run at the location "{{sourceLocationId}}"
    When I POST to /secured/deliveries/line-revisions/preview with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      {
        "blocksSave": true,
        "transactions": [
          {
            "documentReference": "{{deliveryLineReference:Rice 1kg}}",
            "description": "Some of this delivery's stock has already been sent to another branch.",
            "effect": "This line cannot be changed."
          }
        ],
        "ledgerEntries": []
      }
      """
    When I POST to /secured/deliveries/line-revisions with payload:
      """json
      {
        "revisedDeliveryLineId": "{{deliveryLineId:Rice 1kg}}",
        "userProvidedQuantityDelivered": 20,
        "unitId": "{{unitValue}}",
        "unitCost": 9.00,
        "reason": "Transfer test"
      }
      """
    Then the response status should be 400
    And the response error message should be "This change cannot be saved. 1 thing needs fixing."
    And StockRevision table should have no records in database
    And no "PURCHASE_DELIVERY_REVISION" ledger group should exist
    And the location product named "Rice 1kg" should have "8" on hand
    And the location product named "Rice 1kg" should have "5" on hand at the location "{{branchLocationId}}"
