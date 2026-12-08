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
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |

  Scenario: A confirmed sale that was voided comes back with the void and its reason
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "voidSessionId"
    And I POST to /secured/sale-sessions/{{voidSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill
    Then the response status should be 204
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "VOIDED"}
      """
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
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled", "backfilled": true}
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And the Redis sale session {{voidSessionId}} is not stored

  Scenario: A payment taken with the draft, then voided, then the sale voided, come back as one history
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "reopenedSessionId"
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And I DELETE from /secured/sale-sessions/{{reopenedSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    And I POST to /secured/sale-sessions/{{reopenedSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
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
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00", "backfilled": true}
        },
        {
          "action": "SALE_CONFIRMED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"backfilled": true}
        },
        {
          "action": "PAYMENT_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00", "reason": "Wrong tender", "backfilled": true}
        },
        {
          "action": "SALE_VOIDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Customer cancelled", "backfilled": true}
        }
      ]
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And the Redis sale session {{reopenedSessionId}} is not stored
