@consumes-from-kafka
Feature: Editing the lines of a draft stock transfer
  As a manager
  I want the lines of a draft transfer to be saved as I edit them, and a removal to leave my other edits in place
  So that a cashier never loses a change while adjusting a transfer

  Background:
    Given a location named "Branch" exists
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
    And the location product named "Rice 1kg" is available
    And the location product named "Sugar 1kg" is available
    And I POST to /secured/stock-transfers/draft with payload:
      """json
      {"destinationLocationId": "{{branchLocationId}}", "notes": "Draft line test"}
      """
    And I remember the response field "summary.referenceNumber" as "transferReference"

  Scenario: Adding two products gives each its own draft line
    When I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {
        "additions": [
          {"locationProductId": "{{locationProductId:Rice 1kg}}", "quantityDispatched": 5},
          {"locationProductId": "{{locationProductId:Sugar 1kg}}", "quantityDispatched": 2}
        ]
      }
      """
    Then the response status should be 200
    And StockTransferDraftLine table should have exactly 2 records in database
    And StockTransferDraftLine should match example:
      """json
      {"locationProductId": "{{locationProductId:Rice 1kg}}", "userProvidedQuantity": 5}
      """
    And StockTransferDraftLine should match example:
      """json
      {"locationProductId": "{{locationProductId:Sugar 1kg}}", "userProvidedQuantity": 2}
      """
    When I GET from /secured/stock-transfers/{{transferReference}}
    Then the response status should be 200
    And response contains details:
      """json
      {"dispatch": {"lines": [{"quantity": 5}, {"quantity": 2}]}}
      """
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}
      """

  Scenario: A removal deletes its line and keeps a quantity edited on another line in the same request
    Given I add "{{locationProductId:Rice 1kg}}" to the draft transfer "{{transferReference}}" as line "R1" with quantity 5
    And I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 2
    When I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {
        "updates": [{"lineRef": "{{stockTransferLineReference:R1}}", "quantityDispatched": 7}],
        "removals": ["{{stockTransferLineReference:S1}}"]
      }
      """
    Then the response status should be 200
    And StockTransferDraftLine table should have exactly 1 records in database
    And StockTransferDraftLine should match example:
      """json
      {"referenceNumber": "{{stockTransferLineReference:R1}}", "userProvidedQuantity": 7}
      """
    And StockTransferDraftLine should not match example:
      """json
      {"referenceNumber": "{{stockTransferLineReference:S1}}"}
      """
    When I GET from /secured/stock-transfers/{{transferReference}}
    Then the response status should be 200
    And response contains details:
      """json
      {"dispatch": {"lines": [{"dispatchLineReferenceNumber": "{{stockTransferLineReference:R1}}", "quantity": 7}]}}
      """

  Scenario: A removal naming a line that is not on the draft is refused and both lines stay
    Given I add "{{locationProductId:Rice 1kg}}" to the draft transfer "{{transferReference}}" as line "R1" with quantity 5
    And I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 2
    When I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"removals": ["NO-SUCH-LINE"]}
      """
    Then the response status should be 400
    And the response error message should be "Line(s) not found on this draft: NO-SUCH-LINE"
    And StockTransferDraftLine table should have exactly 2 records in database
    And StockTransferDraftLine should match example:
      """json
      {"referenceNumber": "{{stockTransferLineReference:R1}}", "userProvidedQuantity": 5}
      """
    And StockTransferDraftLine should match example:
      """json
      {"referenceNumber": "{{stockTransferLineReference:S1}}", "userProvidedQuantity": 2}
      """
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}
      """

  Scenario: Dispatching a transfer whose lines were all removed is refused and leaves the order and its lines unchanged
    Given I add "{{locationProductId:Rice 1kg}}" to the draft transfer "{{transferReference}}" as line "R1" with quantity 5
    And I add "{{locationProductId:Sugar 1kg}}" to the draft transfer "{{transferReference}}" as line "S1" with quantity 2
    And I POST to /secured/stock-transfers/{{transferReference}}/lines with payload:
      """json
      {"removals": ["{{stockTransferLineReference:R1}}", "{{stockTransferLineReference:S1}}"]}
      """
    And the response status should be 200
    When I POST to /secured/stock-transfers/{{transferReference}}/dispatch
    Then the response status should be 400
    And the response error message should be "Cannot dispatch a transfer with no lines"
    And StockTransferDraftLine table should have no records in database
    And StockTransferDispatchLine table should have no records in database
    And StockTransferOrder should match example:
      """json
      {"referenceNumber": "{{transferReference}}", "status": "DRAFT"}
      """
