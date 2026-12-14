@consumes-from-kafka
Feature: Holding stock for a draft sale
  As a cashier
  I want a saved draft to hold its stock without selling it
  So that the goods are kept for the customer, nobody else can take them and nothing is booked until the sale is confirmed

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a sale customer named "Zed Stores" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft

  Scenario: A saved draft reserves its stock, leaves the shelf count alone and books nothing
    Then Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DRAFT"}
      """
    And StockReservation table should contain exactly these records:
      """json
      [{"saleId": "{{saleId->0}}", "saleLineId": "{{saleLineId->0}}", "storageQuantityReserved": 3}]
      """
    And the location product named "Milk" should have "12" on hand
    And LedgerEntryGroup table should have exactly 1 records in database
    And the Redis sale session {{saleSessionId}} holds:
      """json
      {
        "originalStatus": "DRAFT",
        "saleId": "{{saleId}}",
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 3,
            "lineTotal": 30.00
          }
        ]
      }
      """
    When I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Zed Stores}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 2}]}
      """
    Then response contains details:
      """json
      {"saleLines": [{"quantityOnHand": 12, "quantityReserved": 3, "quantityAvailable": 9}]}
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "header": {
          "contactId": "{{customerId:Zed Stores}}"
        },
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 2,
            "lineTotal": 20.00
          }
        ]
      }
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": null}
      ]
      """

  Scenario: A second draft cannot hold more than is left after the first one's reservation
    Given a sale session for "{{customerId:Zed Stores}}" has "10" of "{{locationProductId:Milk}}"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    Then the response status should be 400
    And the response error should contain "Milk. Available: 9 Pieces, Requested: 10 Pieces"
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": null,
        "saleLines": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "userProvidedQuantity": 10,
            "lineTotal": 100.00
          }
        ]
      }
      """
    And Sale table should have exactly 1 records in database
    And StockReservation table should contain exactly these records:
      """json
      [{"saleId": "{{saleId->0}}", "saleLineId": "{{saleLineId->0}}", "storageQuantityReserved": 3}]
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "DRAFT_SAVED", "outcome": "FAILED", "saleId": null, "failureCode": "SAL08"}
      ]
      """

  Scenario: Discarding a draft releases its stock and keeps the reason with the sale
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    When I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Changed my mind"}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DISCARDED"}
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "DISCARDED", "notes": "Discarded: Changed my mind"}
      """
    And StockReservation table should have exactly 0 records in database
    And LedgerEntryGroup table should have exactly 1 records in database
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {
          "action": "SALE_DISCARDED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId}}",
          "details": {"reason": "Changed my mind"}
        }
      ]
      """

  Scenario: Notes can still be changed on a sale after it is confirmed
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    When I PUT to /secured/sales/{{saleId}}/notes with payload:
      """json
      {"notes": "Deliver on Friday"}
      """
    Then the response status should be 200
    And Sale should exist in database with id {{saleId}} and options:
      """json
      {"status": "CONFIRMED", "notes": "Deliver on Friday"}
      """
    And the Redis sale session {{saleSessionId}} is not stored
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}"},
        {"action": "NOTES_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId}}", "details": {"changed": true}}
      ]
      """
