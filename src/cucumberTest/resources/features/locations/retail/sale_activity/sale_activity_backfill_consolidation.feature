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
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |

  Scenario: Consolidated sales come back as two voided sources and one new draft, without the consolidation steps
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I remember the response field "id" as "firstSaleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
    And Sale table should have exactly 3 records in database
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill
    Then the response status should be 204
    And Sale activity table should contain exactly these records:
      """json
      [
        {
          "action": "SALE_CONFIRMED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces", "backfilled": true}
        },
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"reason": "Consolidated into {{saleReference}}", "backfilled": true}
        },
        {
          "action": "SALE_CONFIRMED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "4 Pieces", "backfilled": true}
        },
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"reason": "Consolidated into {{saleReference}}", "backfilled": true}
        },
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->2}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->2}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "7 Pieces", "backfilled": true}
        }
      ]
      """
    And the Sale activity rows of sale "{{saleId->0}}" should share one session
    And the Sale activity rows of sale "{{saleId->2}}" should share one session
    And the Sale activity rows of sales "{{saleId->0}}" and "{{saleId->1}}" should be in different sessions
    And the Sale activity rows of sales "{{saleId->0}}" and "{{saleId->2}}" should be in different sessions
    And the Redis sale session {{firstSaleSessionId}} is not stored
    And the Redis sale session {{saleSessionId}} is not stored

  Scenario: Consolidated drafts come back as two discarded sources and one new draft
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I remember the response field "id" as "firstSaleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "saleReference"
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
          "saleId": "{{saleId->0}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "3 Pieces", "backfilled": true}
        },
        {
          "action": "SALE_DISCARDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"reason": "Consolidated into {{saleReference}}", "backfilled": true}
        },
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "4 Pieces", "backfilled": true}
        },
        {
          "action": "SALE_DISCARDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"reason": "Consolidated into {{saleReference}}", "backfilled": true}
        },
        {
          "action": "DRAFT_SAVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->2}}",
          "details": {"backfilled": true}
        },
        {
          "action": "LINE_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->2}}",
          "details": {"product": "{{locationProductReference:Milk}} - Milk", "quantity": "7 Pieces", "backfilled": true}
        }
      ]
      """
    And the Redis sale session {{firstSaleSessionId}} is not stored
    And the Redis sale session {{saleSessionId}} is not stored
