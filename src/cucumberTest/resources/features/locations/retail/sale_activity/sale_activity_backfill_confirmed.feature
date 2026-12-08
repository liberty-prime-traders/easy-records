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
    And a payment method named "Till" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |

  Scenario: A dry run writes nothing, the backfill writes the sale's history once, and a second run adds nothing
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    Then Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "CONFIRMED"}
      """
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill/preview
    Then the response status should be 200
    And response contains details:
      """json
      {"locations": [{"saleCount": 1, "salesWithoutAuditHistoryCount": 0, "activityRowCount": 3}]}
      """
    And Sale activity table should have no records in database
    When I POST to /secured/admin-data/sale-activity/backfill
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
          "action": "SALE_CONFIRMED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"backfilled": true}
        }
      ]
      """
    When I POST to /secured/admin-data/sale-activity/backfill
    Then the response status should be 204
    And Sale activity table should have exactly 3 records in database
    And the Sale activity rows of sale "{{saleId}}" should share one session
    And the Redis sale session {{saleSessionId}} is not stored

  Scenario: A sale confirmed in one step is written as confirmed, with its discount, its payment and the payment's void
    Given I POST to /secured/sale-sessions with payload:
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
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "paymentSessionId"
    And I POST to /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And I DELETE from /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    And I PUT into /secured/sales/{{saleId}}/notes with payload:
      """json
      {"notes": "Deliver on Friday"}
      """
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
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00", "backfilled": true}
        },
        {
          "action": "PAYMENT_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00", "reason": "Wrong tender", "backfilled": true}
        },
        {
          "action": "NOTES_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"after": "Deliver on Friday", "backfilled": true}
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And the Redis sale session {{paymentSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "saleAdjustments": [{"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "direction": "DISCOUNT"}],
        "salePayments": [{"identity": {"id": "{{salePaymentId}}"}, "amount": 10.00, "voidedReason": "Wrong tender"}]
      }
      """
