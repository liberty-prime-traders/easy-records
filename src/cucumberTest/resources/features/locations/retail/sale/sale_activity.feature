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
    And a payment method named "Till" exists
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
    And Sale activity should match example:
      """json
      {"action": "NOTES_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}", "details": {"changed": true}}
      """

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

  Scenario: A walk-in payment taken off before the sale is confirmed is recorded as removed, by method name
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    When I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    Then the response status should be 200
    And I remember the response field "salePayments[0].identity.transientId" as "salePaymentIdentity"
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"transientId": "{{salePaymentIdentity}}"}}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"salePayments": []}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}"},
        {
          "action": "PAYMENT_ADDED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        },
        {
          "action": "PAYMENT_REMOVED",
          "outcome": "SUCCEEDED",
          "sessionId": "{{saleSessionId}}",
          "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
        }
      ]
      """

  Scenario: Taking a recorded payment off a confirmed sale is recorded as a void, not a removal
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    Then the response status should be 200
    And Sale activity should match example:
      """json
      {
        "action": "PAYMENT_VOIDED",
        "outcome": "SUCCEEDED",
        "sessionId": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "details": {"paymentMethod": "Till", "amount": "KES 10.00"}
      }
      """
    And Sale activity should not match example:
      """json
      {"action": "PAYMENT_REMOVED"}
      """

  Scenario: A refused void of a recorded payment is recorded as a refused void
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I remember the response field "salePayments[0].identity.id" as "salePaymentId"
    And I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Wrong tender"}
      """
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"identity": {"id": "{{salePaymentId}}"}, "voidReason": "Again"}
      """
    Then the response status should be 400
    And Sale activity should match example:
      """json
      {
        "action": "PAYMENT_VOIDED",
        "outcome": "FAILED",
        "sessionId": "{{saleSessionId}}",
        "saleId": "{{saleId}}",
        "failureCode": "PAY07"
      }
      """
    And SalePaymentVoid table should have exactly 1 records in database
    And Sale activity should not match example:
      """json
      {"action": "PAYMENT_REMOVED"}
      """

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
    When I GET from /secured/sale-sessions/{{saleSessionId}}
    Then response contains details with exact lists:
      """json
      {"saleLines": [{"quantity": 3}]}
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
    When I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{saleLineIdentity}}"}]}
      """
    Then the response status should be 200
    And response contains details with exact lists:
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
    When I DELETE to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"identity": {"transientId": "{{saleAdjustmentIdentity}}"}}
      """
    Then the response status should be 200
    And response contains details with exact lists:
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
