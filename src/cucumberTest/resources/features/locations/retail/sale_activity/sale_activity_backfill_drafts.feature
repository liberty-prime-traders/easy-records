@sale-activity-suppressed @consumes-from-kafka
Feature: Writing sale history for sales saved before activity was recorded
  As a manager
  I want sales made while no activity was recorded to get their history from the audit trail
  So that the history screen is complete for old sales too

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Tea" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a sale customer named "Zed Stores" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And the location product named "Milk" is available
    And the location product named "Tea" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And the location product "{{locationProductId:Tea}}" is priced at "40.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And stock of "{{locationProductId:Tea}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 15.00     |

  Scenario: A draft edited before it was confirmed keeps each edit: quantity, removed line, new customer
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {"locationProductId": "{{locationProductId:Milk}}", "quantity": 3},
          {"locationProductId": "{{locationProductId:Tea}}", "quantity": 2}
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "saleLines.find { it.quantity == 3 }.identity.id" as "milkLine"
    And I remember the response field "saleLines.find { it.quantity == 2 }.identity.id" as "teaLine"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [{"identity": {"id": "{{milkLine}}"}, "quantity": 4, "unitId": "{{unitValue}}"}],
        "removals": [{"id": "{{teaLine}}"}]
      }
      """
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"contactId": "{{customerId:Zed Stores}}"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill
    Then the response status should be 204
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces", "backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Tea}} - Tea", "quantity": "2 Pieces", "backfilled": true}
        },
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {
            "product": "{{locationProductReference:Milk}} - Milk",
            "before": "3 Pieces",
            "after": "4 Pieces",
            "backfilled": true
          }
        },
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Tea}} - Tea", "backfilled": true}
        },
        {
          "action": "CONTACT_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"before": "{{customerId:Mara Traders}}", "after": "{{customerId:Zed Stores}}", "backfilled": true}
        },
        {
          "action": "SALE_CONFIRMED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"backfilled": true}
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} is not stored

  Scenario: A draft discount and its removal, then a line discount, come back in the order they were made
    Given the adjustment reason "Rush / Priority Processing" is remembered
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "direction": "DISCOUNT", "percentage": 10.00}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "saleLines[0].identity.id" as "lineId"
    And I remember the response field "saleAdjustments[0].identity.id" as "orderAdjustmentId"
    And I DELETE from /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"identity": {"id": "{{orderAdjustmentId}}"}}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {"id": "{{lineId}}"},
        "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
        "direction": "SURCHARGE",
        "percentage": 5.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill
    Then the response status should be 204
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces", "backfilled": true}
        },
        {
          "action": "ADJUSTMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "lineScoped": false, "backfilled": true}
        },
        {
          "action": "ADJUSTMENT_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "lineScoped": false, "backfilled": true}
        },
        {
          "action": "ADJUSTMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {
            "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
            "lineScoped": true,
            "backfilled": true
          }
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "saleLines": [
          {"identity": {"id": "{{lineId}}"}, "locationProductId": "{{locationProductId:Milk}}", "userProvidedQuantity": 3}
        ],
        "saleAdjustments": [
          {
            "adjustmentReasonId": "{{adjustmentReasonId:Rush / Priority Processing}}",
            "direction": "SURCHARGE",
            "relatedSaleLineIdentity": {"id": "{{lineId}}"}
          }
        ]
      }
      """
