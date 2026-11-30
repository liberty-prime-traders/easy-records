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
    And a payment method named "Till" exists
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=true
    Then the response status should be 204
    And Sale activity table should have no records in database
    When I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
    When I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
    Then the response status should be 204
    And Sale activity table should have exactly 3 records in database
    And the Sale activity rows of sale "{{saleId}}" should share one session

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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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

  Scenario: A discarded draft comes back as discarded with its reason and no notes change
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
    And I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Changed my mind"}
      """
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
    Then the response status should be 204
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DISCARDED"}
      """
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
          "action": "SALE_DISCARDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Changed my mind", "backfilled": true}
        }
      ]
      """

  Scenario: Consolidated sales come back as two voided sources and one new draft, without the consolidation steps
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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

  Scenario: A line moved to another unit keeps the change of unit, naming the product
    Given a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-pc}}" exists
    And the location product named "Bar soap" is available
    And the location product "{{locationProductId:Bar soap}}" is priced at "10.00"
    And stock of "{{locationProductId:Bar soap}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 100      | 1.00      |
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "saleLines[0].identity.id" as "soapLine"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"id": "{{soapLine}}"}, "quantity": 1, "unitId": "{{unitValue:cg-pk}}"}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
          "details": {"product": "{{locationProductReference:Bar soap}} - Bar soap", "backfilled": true}
        },
        {
          "action": "LINE_UNIT_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {
            "product": "{{locationProductReference:Bar soap}} - Bar soap",
            "before": "{{unitValue:cg-pc}}",
            "after": "{{unitValue:cg-pk}}",
            "backfilled": true
          }
        }
      ]
      """

  Scenario: Sold by, date sold and notes changed on a saved draft each keep their own change, dates in UTC
    Given a user "sam.seller@example.com" named "Sam Seller" who is an active organization member
    And the user "sam.seller@example.com" is remembered under the name "Sam Seller"
    And a user "tina.teller@example.com" named "Tina Teller" who is an active organization member
    And the user "tina.teller@example.com" is remembered under the name "Tina Teller"
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"notes": "Deliver Monday", "soldById": "{{userId:Sam Seller}}", "dateSold": "2026-01-05T10:00:00Z"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"notes": null, "soldById": "{{userId:Tina Teller}}", "dateSold": "2026-01-06T10:00:00Z"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
          "action": "SOLD_BY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"before": "{{userId:Sam Seller}}", "after": "{{userId:Tina Teller}}", "backfilled": true}
        },
        {
          "action": "DATE_SOLD_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"before": "2026-01-05T10:00:00Z", "after": "2026-01-06T10:00:00Z", "backfilled": true}
        },
        {
          "action": "NOTES_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"before": "Deliver Monday", "after": null, "backfilled": true}
        }
      ]
      """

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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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

  Scenario: A draft that carried notes and was discarded keeps its reason and no notes change
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"notes": "Deliver Monday"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Changed my mind"}
      """
    And Sale activity table should have no records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
          "action": "SALE_DISCARDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Changed my mind", "backfilled": true}
        }
      ]
      """

  Scenario: Consolidated drafts come back as two discarded sources and one new draft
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
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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

  Scenario: A sale whose activity was recorded is left alone while an unrecorded sale gets its history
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
    And sale activity recording is switched back on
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
    And Sale activity table should have exactly 3 records in database
    When I am authenticated as a platform admin
    And I POST to /secured/admin-data/sale-activity/backfill?dryRun=false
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
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"}
      ]
      """
