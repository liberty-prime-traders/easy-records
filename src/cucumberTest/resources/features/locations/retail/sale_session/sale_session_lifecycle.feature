@consumes-from-kafka
Feature: Opening, reopening and abandoning a sale session
  As a cashier
  I want a session to open for a customer and to disappear when I abandon it
  So that I only ever see the sales I am still working on

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand

  Scenario: Starting a session for a customer opens an empty draft with no total
    When I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "contactId": "{{customerId:Mara Traders}}",
        "contactLabel": "Mara Traders",
        "walkInCustomer": false,
        "saleStatus": "DRAFT",
        "totals": {"subtotal": 0, "receivableTotal": 0, "balance": 0}
      }
      """
    When I remember the response field "id" as "saleSessionId"
    And I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details:
      """json
      {"id": "{{saleSessionId}}", "contactLabel": "Mara Traders", "saleStatus": "DRAFT"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "saleId": null,
        "header": {
          "contactId": "{{customerId:Mara Traders}}"
        },
        "saleLines": [],
        "saleAdjustments": [],
        "salePayments": [],
        "totals": {
          "subtotal": 0,
          "receivableTotal": 0,
          "balance": 0
        }
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "SALE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "saleId": null
        }
      ]
      """

  Scenario: An abandoned session disappears from the open sessions
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{saleSessionId}}", "contactLabel": "Mara Traders"}
      """
    When I DELETE to /secured/sale-sessions/unsaved/{{saleSessionId}}
    Then the response status should be 200
    And the Redis sale session {{saleSessionId}} is not stored
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{saleSessionId}}"}
      """
    And Sale table should have exactly 0 records in database
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "SALE_STARTED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "saleId": null
        },
        {
          "action": "SESSION_ABANDONED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "saleId": null
        }
      ]
      """

  Scenario: An abandoned session cannot be reopened
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I DELETE from /secured/sale-sessions/unsaved/{{saleSessionId}}
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then the response status should be 400
    And the response error message should be "Sale session {{saleSessionId}} not found or expired"
    And the Redis sale session {{saleSessionId}} is not stored
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{saleSessionId}}"}
      """
