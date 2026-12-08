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

  Scenario: Opening a session records that it started before any sale exists
    When I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"contactLabel": "Mara Traders", "saleStatus": "DRAFT", "totals": {"subtotal": 0}}
      """
    When I remember the response field "id" as "saleSessionId"
    Then Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null}
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "saleId": null,
        "header": {"contactId": "{{customerId:Mara Traders}}"},
        "saleLines": []
      }
      """

  Scenario: Saving the first draft attaches the sale to the changes made before it existed
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleLines": [{"quantity": 3, "lineTotal": 30.00}], "totals": {"subtotal": 30.00}}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    And response contains details:
      """json
      {"saleId": "{{saleId}}", "saleStatus": "DRAFT"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "originalStatus": "DRAFT",
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 3,
            "defaultSalePrice": 10.00,
            "lineTotal": 30.00
          }
        ],
        "totals": {"subtotal": 30.00}
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"},
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces"}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"}
      ]
      """

  Scenario: A confirmation that is refused leaves no sale but keeps the refusal on record
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 400
    And the response error message should be "Sale must have at least one line"
    And Sale table should have no records in database
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null},
        {
          "action": "SALE_CONFIRMED",
          "outcome": "FAILED",
          "sessionId": "{{saleSessionId}}",
          "saleId": null,
          "failureCode": "SAL19",
          "failureMessage": "Sale must have at least one line"
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "originalStatus": "DRAFT",
        "saleId": null,
        "header": {"contactId": "{{customerId:Mara Traders}}"},
        "saleLines": []
      }
      """

  Scenario: Confirming a sale records the confirmation against that sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    And response contains details:
      """json
      {"saleId": "{{saleId}}", "saleStatus": "CONFIRMED"}
      """
    And Sale activity should match example:
      """json
      {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"}
      """
    And the Redis sale session {{saleSessionId}} is not stored

  Scenario: Voiding a confirmed sale records the reason it was voided
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleId": "{{saleId}}", "saleStatus": "CONFIRMED"}
      """
    When I remember the response field "id" as "saleSessionId"
    Then Sale activity should match example:
      """json
      {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer changed their order"}
      """
    Then the response status should be 200
    And Sale activity should match example:
      """json
      {
        "action": "SALE_VOIDED",
        "outcome": "SUCCEEDED",
        "sessionId": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "details": {"reason": "Customer changed their order"}
      }
      """
    And the Redis sale session {{saleSessionId}} is not stored

  Scenario: Leaving a saved sale records the abandoned session, and opening the sale again records it was opened
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I DELETE to /secured/sale-sessions/unsaved/{{saleSessionId}}
    Then the response status should be 200
    And Sale activity should match example:
      """json
      {"action": "SESSION_ABANDONED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"}
      """
    And the Redis sale session {{saleSessionId}} is not stored
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And I remember the response field "id" as "saleSessionId"
    And Sale activity should match example:
      """json
      {"action": "SALE_OPENED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId}}"}
      """
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DRAFT"}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "originalStatus": "DRAFT",
        "saleLines": [
          {"locationProductId": "{{locationProductId:Milk}}", "userProvidedQuantity": 3}
        ]
      }
      """

  Scenario: Discarding a sale that was never saved records the discard and leaves no sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Customer left"}
      """
    Then the response status should be 200
    And Sale table should have no records in database
    And Sale activity should match example:
      """json
      {"action": "SALE_DISCARDED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": null}
      """
    And the Redis sale session {{saleSessionId}} is not stored
