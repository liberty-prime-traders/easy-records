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
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {"saleLines": [{"identity": {"id": "{{soapLine}}"}, "unitId": "{{unitValue:cg-pk}}", "userProvidedQuantity": 1}]}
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
    And the Redis sale session {{saleSessionId}} holds:
      """json
      {"header": {"soldById": "{{userId:Tina Teller}}", "dateSold": "2026-01-06T10:00:00Z", "notes": null}}
      """

  Scenario: A sale whose activity was recorded is left alone while an unrecorded sale gets its history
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
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "sessionId": "{{saleSessionId}}", "saleId": "{{saleId->1}}"}
      ]
      """
    And the Redis sale session {{firstSaleSessionId}} is not stored
    And the Redis sale session {{saleSessionId}} is not stored
