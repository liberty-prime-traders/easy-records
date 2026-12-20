@consumes-from-kafka
Feature: Counting, reviewing and posting a stock count
  As a stock manager
  I want to count stock, have the variances reviewed and post the approved count
  So that the stock on hand matches what is physically on the shelf

  Background:
    Given the location user "org-user@test.local" has the location role "MANAGE_STOCK_COUNTS"
    And a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And the location product named "Milk" is available
    And opening stock of "10" is declared for "{{locationProductId:Milk}}" at a unit cost of "5.00"
    And the location product named "Milk" should have "10" on hand

  Scenario: A draft count starts with one line for each active location product
    When I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": true}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "DRAFT", "blind": true, "lineCount": 0}
      """
    And I remember the response field "id" as "stockCountId"
    When I PUT to /secured/stock-counts/{{stockCountId}} with payload:
      """json
      {"countDate": "{{today}}", "blind": false}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "DRAFT", "blind": false}
      """
    When I POST to /secured/stock-counts/{{stockCountId}}/start
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "OPEN", "lineCount": 1, "countedLineCount": 0}
      """
    And StockCount table should have exactly 1 records in database
    And StockCountLine table should have exactly 1 records in database

  Scenario: A blind count hides expected stock while open and shows it to the reviewer
    Given I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": true}
      """
    And I remember the response field "id" as "stockCountId"
    When I POST to /secured/stock-counts/{{stockCountId}}/start
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "OPEN", "varianceStorageQuantity": null, "varianceLineCount": null, "lines": [{"expectedStorageQuantity": null, "reasons": [], "decision": null}]}
      """
    And I remember the response field "lines[0].id" as "milkLineId"
    When I PUT to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}} with payload:
      """json
      {"userProvidedQuantity": 8, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageCountedQuantity": 8}
      """
    Then the response status should be 200
    When I POST to /secured/stock-counts/{{stockCountId}}/close
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "REVIEW", "varianceStorageQuantity": -2, "varianceLineCount": 1, "startedBy": "Fake Organization User", "lines": [{"expectedStorageQuantity": 10, "storageCountedQuantity": 8}]}
      """

  Scenario: A shrinkage is only approved once its reasons add up, then reduces stock and closes the count
    Given I POST to /secured/stock-movement-reasons with payload:
      """json
      {"name": "Spoiled", "movementTypes": ["STOCK_ADJUSTMENT_DECREASE"]}
      """
    And I remember the response field "id" as "spoiledReasonId"
    And I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": false}
      """
    And I remember the response field "id" as "stockCountId"
    And I POST to /secured/stock-counts/{{stockCountId}}/start
    And I remember the response field "lines[0].id" as "milkLineId"
    And I PUT to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}} with payload:
      """json
      {"userProvidedQuantity": 8, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageCountedQuantity": 8}
      """
    And I POST to /secured/stock-counts/{{stockCountId}}/close
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "FULL"}
      """
    Then the response status should be 400
    When I POST to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/reasons with payload:
      """json
      {"stockMovementReasonId": "{{spoiledReasonId}}", "userProvidedQuantity": 2, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageQuantity": 2}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"lines": [{"reasons": [{"stockMovementReasonId": "{{spoiledReasonId}}", "storageQuantity": 2, "surplusCost": null}]}]}
      """
    And I remember the response field "lines[0].reasons[0].id" as "spoiledSplitId"
    When I DELETE to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/reasons/{{spoiledSplitId}}
    Then the response status should be 200
    And response contains details:
      """json
      {"lines": [{"reasons": []}]}
      """
    When I POST to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/reasons with payload:
      """json
      {"stockMovementReasonId": "{{spoiledReasonId}}", "userProvidedQuantity": 2, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageQuantity": 2}
      """
    Then the response status should be 200
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "FULL"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "CLOSING", "countType": "FULL"}
      """
    And the location product named "Milk" should have "8" on hand
    When I GET to /secured/stock-counts/{{stockCountId}}
    Then response contains details:
      """json
      {"status": "CLOSED"}
      """

  Scenario: A surplus needs a unit cost before approval, then adds stock at that cost
    Given I POST to /secured/stock-movement-reasons with payload:
      """json
      {"name": "Found in back room", "movementTypes": ["STOCK_ADJUSTMENT_INCREASE"]}
      """
    And I remember the response field "id" as "foundReasonId"
    And I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": false}
      """
    And I remember the response field "id" as "stockCountId"
    And I POST to /secured/stock-counts/{{stockCountId}}/start
    And I remember the response field "lines[0].id" as "milkLineId"
    And I PUT to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}} with payload:
      """json
      {"userProvidedQuantity": 12, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageCountedQuantity": 12}
      """
    And I POST to /secured/stock-counts/{{stockCountId}}/close
    And I POST to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/reasons with payload:
      """json
      {"stockMovementReasonId": "{{foundReasonId}}", "userProvidedQuantity": 2, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1, "storageQuantity": 2}
      """
    And I remember the response field "lines[0].reasons[0].id" as "foundSplitId"
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "PARTIAL"}
      """
    Then the response status should be 400
    When I PUT to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/reasons/{{foundSplitId}}/surplus-cost with payload:
      """json
      {"unitCost": 6.00, "unitId": "{{unitValue}}", "storageUnitsPerUserProvidedUnit": 1}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"lines": [{"reasons": [{"id": "{{foundSplitId}}", "surplusCost": 6.00}]}]}
      """
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "PARTIAL"}
      """
    Then the response status should be 200
    And the location product named "Milk" should have "12" on hand
    When I GET to /secured/stock-counts/{{stockCountId}}
    Then response contains details:
      """json
      {"status": "CLOSED", "countType": "PARTIAL"}
      """

  Scenario: A full count needs a decision on every uncounted line, and zeroing it clears the stock
    Given I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": false}
      """
    And I remember the response field "id" as "stockCountId"
    And I POST to /secured/stock-counts/{{stockCountId}}/start
    And I remember the response field "lines[0].id" as "milkLineId"
    And I POST to /secured/stock-counts/{{stockCountId}}/close
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "FULL"}
      """
    Then the response status should be 400
    When I PUT to /secured/stock-counts/{{stockCountId}}/lines/{{milkLineId}}/review with payload:
      """json
      {"decision": "ZERO"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"lines": [{"decision": "ZERO", "storageCountedQuantity": null}]}
      """
    When I POST to /secured/stock-counts/{{stockCountId}}/approve with payload:
      """json
      {"countType": "FULL"}
      """
    Then the response status should be 200
    And the location product named "Milk" should have "0" on hand
    When I GET to /secured/stock-counts/{{stockCountId}}
    Then response contains details:
      """json
      {"status": "CLOSED"}
      """

  Scenario: Sending a count back reopens it for counting and leaves stock untouched
    Given I POST to /secured/stock-counts with payload:
      """json
      {"countDate": "{{today}}", "blind": true}
      """
    And I remember the response field "id" as "stockCountId"
    And I POST to /secured/stock-counts/{{stockCountId}}/start
    And I POST to /secured/stock-counts/{{stockCountId}}/close
    When I POST to /secured/stock-counts/{{stockCountId}}/send-back
    Then the response status should be 200
    And response contains details:
      """json
      {"status": "OPEN", "lines": [{"expectedStorageQuantity": null}]}
      """
    And the location product named "Milk" should have "10" on hand
