@consumes-from-kafka
Feature: Warning a colleague who opens a sale someone else is working on
  As a cashier
  I want to be told when a colleague is working on the sale I am opening
  So that two of us do not change the same sale at the same time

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
    And a user "ada@test.local" named "Ada Lovelace" who is an active organization member
    And the user "ada@test.local" is an active member of the location
    And the user "ada@test.local" is remembered under the name "Ada Lovelace"
    And I POST to /secured/sale-sessions with payload:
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

  Scenario: A colleague opening a sale that was just worked on gets the same session with a warning
    Given I am authenticated as the user "ada@test.local"
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "id": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "contactLabel": "Mara Traders",
        "uiOptions": {
          "showActiveUserWarning": true
        }
      }
      """
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId}}",
          "status": "DRAFT",
          "subtotal": 30.0
        }
      ]
      """

  Scenario: Opening your own sale again raises no warning
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"id": "{{saleSessionId}}", "saleId": "{{saleId}}", "uiOptions": {"showActiveUserWarning": false}}
      """

  Scenario: Taking over the session clears the warning for the colleague
    Given I am authenticated as the user "ada@test.local"
    And I GET from /secured/sale-sessions/{{saleSessionId}}
    When I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"id": "{{saleSessionId}}", "uiOptions": {"showActiveUserWarning": false}}
      """
    And the Redis sale session {{saleSessionId}} holds:
      """json
      {"lastAccessedById": "{{userId:Ada Lovelace}}"}
      """
