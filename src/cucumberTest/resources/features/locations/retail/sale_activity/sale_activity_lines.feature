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

  Scenario: A line quantity refused before the request reaches the sale is still recorded
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": -1, "unitId": "{{unitValue}}"}]}
      """
    Then the response status should be 400
    And the response error message should be "Quantity must not be negative"
    And Sale activity should match example:
      """json
      {
        "action": "LINE_QUANTITY_CHANGED",
        "outcome": "FAILED",
        "sessionId": "{{saleSessionId}}",
        "failureCode": "REQ01",
        "failureMessage": "Quantity must not be negative"
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "userProvidedQuantity": 3, "lineTotal": 30.00}]}
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": [{"quantity": 3}]}
      """

  Scenario: Changing a line quantity and then removing the line records both, naming the product
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 5, "unitId": "{{unitValue}}"}]}
      """
    Then the response status should be 200
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleLines": [{"locationProductId": "{{locationProductId:Milk}}", "userProvidedQuantity": 5, "lineTotal": 50.00}]}
      """
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{saleLineIdentity}}"}]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleLines": []}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleLines": []}
      """
    And Sale activity should match example:
      """json
      {
        "action": "LINE_QUANTITY_CHANGED",
        "outcome": "SUCCEEDED",
        "sessionId": "{{saleSessionId}}",
        "details": {"product": "{{locationProductReference:Milk}} - Milk", "before": "3 Pieces", "after": "5 Pieces"}
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "LINE_REMOVED",
        "outcome": "SUCCEEDED",
        "sessionId": "{{saleSessionId}}",
        "details": {"product": "{{locationProductReference:Milk}} - Milk"}
      }
      """

  Scenario: Adding and removing a discount records both, naming the reason
    Given the adjustment reason "Loyalty Reward" is remembered
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    Then the response status should be 200
    And I remember the response field "saleAdjustments[0].identity.transientId" as "saleAdjustmentIdentity"
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleAdjustments": [
          {
            "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
            "direction": "DISCOUNT",
            "relatedSaleLineIdentity": null
          }
        ]
      }
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"identity": {"transientId": "{{saleAdjustmentIdentity}}"}}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {"saleAdjustments": []}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleAdjustments": []}
      """
    And Sale activity should match example:
      """json
      {
        "action": "ADJUSTMENT_ADDED",
        "sessionId": "{{saleSessionId}}",
        "details": {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "lineScoped": false}
      }
      """
    And Sale activity should match example:
      """json
      {
        "action": "ADJUSTMENT_REMOVED",
        "sessionId": "{{saleSessionId}}",
        "details": {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "lineScoped": false}
      }
      """
    When I GET from /secured/sale-sessions/{{saleSessionId}}/activity
    Then the response status should be 200
    And response contains item with details:
      """json
      {
        "action": "ADJUSTMENT_ADDED",
        "details": [{"key": "adjustmentReason", "value": "Loyalty Reward"}, {"key": "lineScoped", "value": false}]
      }
      """
