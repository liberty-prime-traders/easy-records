@consumes-from-kafka
Feature: Recording what happens to a sale and its session
  As a manager
  I want every change to a sale session and its sale to be on record, including refused attempts
  So that I can see who did what and why something did not go through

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

  Scenario: Editing the notes of a sale outside any session records the change against that sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    Then the response status should be 200
    When I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    When I PUT to /secured/sales/{{saleId}}/notes with payload:
      """json
      {"notes": "Called ahead"}
      """
    Then the response status should be 200
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"notes": "Called ahead"}
      """
    And Sale activity should match example:
      """json
      {"action": "NOTES_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}", "details": {"changed": true}}
      """

  Scenario: The activity of a session lists its own changes and the changes made to the sale it became
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    Then the response status should be 200
    When I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    When I GET from /secured/sale-sessions/{{saleSessionId}}/activity
    Then the response status should be 200
    And response contains details with exact lists in order:
      """json
      [
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "createdByName": "Fake Organization User"},
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "createdByName": "Fake Organization User",
          "details": [
            {"key": "product", "value": "{{locationProductReference:Milk}} - Milk", "layout": "INLINE"},
            {"key": "quantity", "value": "3 Pieces", "layout": "INLINE"}
          ]
        },
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "createdByName": "Fake Organization User"}
      ]
      """
    And response contains no item with details:
      """json
      {"sessionId": "{{saleSessionId}}"}
      """
    And response contains no item with details:
      """json
      {"saleId": "{{saleId}}"}
      """

  Scenario: Changing the customer and the notes in a session records each change, naming the customers
    Given a sale customer named "Abel Mutua" exists
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}", "notes": "Deliver on Friday"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"contactLabel": "Abel Mutua", "notes": "Deliver on Friday"}
      """
    And the Redis sale session {{saleSessionId}} holds:
      """json
      {"header": {"contactId": "{{customerId:Abel Mutua}}", "notes": "Deliver on Friday"}}
      """
    And Sale activity should match example:
      """json
      {
        "action": "CONTACT_CHANGED",
        "sessionId": "{{saleSessionId}}",
        "details": {"before": "{{customerId:Mara Traders}}", "after": "{{customerId:Abel Mutua}}"}
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "NOTES_CHANGED",
        "sessionId": "{{saleSessionId}}",
        "details": {"before": null, "after": "Deliver on Friday"}
      }
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}/activity
    Then the response status should be 200
    And response contains item with details:
      """json
      {
        "action": "CONTACT_CHANGED",
        "details": [{"key": "before", "value": "Mara Traders"}, {"key": "after", "value": "Abel Mutua"}]
      }
      """
