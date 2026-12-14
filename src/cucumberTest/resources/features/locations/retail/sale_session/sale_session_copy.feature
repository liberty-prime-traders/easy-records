@consumes-from-kafka
Feature: Copying a sale into a new session
  As a cashier
  I want to start a new sale from an earlier one
  So that a repeat order does not need to be keyed in again and the earlier sale stays as it was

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
    And the location product named "Milk" should have "12" on hand

  Scenario: Copying a draft opens an unsaved session with its lines, discount and notes and leaves the draft as it was
    Given the adjustment reason "Loyalty Reward" is remembered
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT into /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"notes": "Deliver before noon"}
      """
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "direction": "DISCOUNT", "percentage": 10.00}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "saleLines[0].identity.id" as "draftLine"
    When I POST to /secured/sale-sessions with payload:
      """json
      {"copyFromSaleId": "{{saleId}}"}
      """
    Then the response status should be 200
    And response contains details with exact lists:
      """json
      {
        "contactLabel": "Mara Traders",
        "saleStatus": "DRAFT",
        "notes": "Deliver before noon",
        "saleLines": [
          {
            "productLabel": "{{locationProductReference:Milk}} - Dairy - Milk",
            "quantity": 3,
            "unitPrice": 10.00,
            "lineTotal": 30.00
          }
        ],
        "saleAdjustments": [
          {
            "adjustmentReason": "Loyalty Reward",
            "direction": "DISCOUNT",
            "value": 10.00,
            "calculatedAmount": 3.00
          }
        ],
        "salePayments": [],
        "totals": {
          "subtotal": 30.00,
          "orderLevelDiscountTotal": 3.00,
          "paymentTotal": 0,
          "receivableTotal": 27.00,
          "balance": 27.00
        }
      }
      """
    And I remember the response field "id" as "copySessionId"
    And I remember the response field "saleLines[0].identity.transientId" as "copyLineIdentity"
    And the Redis sale session {{copySessionId}} holds exactly:
      """json
      {
        "header": {
          "contactId": "{{customerId:Mara Traders}}",
          "notes": "Deliver before noon"
        },
        "saleId": null,
        "saleLines": [
          {
            "productLabel": "{{locationProductReference:Milk}} - Dairy - Milk",
            "userProvidedQuantity": 3,
            "defaultSalePrice": 10.00,
            "lineTotal": 30.00
          }
        ],
        "saleAdjustments": [
          {
            "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
            "direction": "DISCOUNT",
            "value": 10.00
          }
        ],
        "totals": {
          "subtotal": 30.00,
          "orderLevelDiscountTotal": 3.00,
          "receivableTotal": 27.00,
          "balance": 27.00
        }
      }
      """
    And the Redis sale session {{saleSessionId}} holds exactly:
      """json
      {
        "saleId": "{{saleId}}",
        "header": {
          "notes": "Deliver before noon"
        },
        "saleLines": [
          {
            "userProvidedQuantity": 3,
            "defaultSalePrice": 10.00,
            "lineTotal": 30.00
          }
        ],
        "saleAdjustments": [
          {
            "direction": "DISCOUNT",
            "value": 10.00
          }
        ],
        "totals": {
          "subtotal": 30.00,
          "orderLevelDiscountTotal": 3.00,
          "receivableTotal": 27.00,
          "balance": 27.00
        }
      }
      """
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{copySessionId}}", "contactLabel": "Mara Traders"}
      """
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId}}",
          "status": "DRAFT",
          "notes": "Deliver before noon",
          "subtotal": 30.0
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "id": "{{draftLine}}",
          "saleId": "{{saleId}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}",
          "direction": "DISCOUNT",
          "value": 10.0,
          "calculatedAmount": 3.0
        }
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}",
          "saleLineId": "{{draftLine}}",
          "storageQuantityReserved": 3
        }
      ]
      """
    When I PUT to /secured/sale-sessions/{{copySessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{copyLineIdentity}}"}, "quantity": 5, "unitId": "{{unitValue}}"}
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleLines": [{"quantity": 5, "lineTotal": 50.00}], "totals": {"subtotal": 50.00}}
      """
    And the Redis sale session {{copySessionId}} holds exactly:
      """json
      {
        "saleLines": [
          {
            "userProvidedQuantity": 5,
            "defaultSalePrice": 10.00,
            "lineTotal": 50.00
          }
        ],
        "totals": {
          "subtotal": 50.00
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
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "id": "{{draftLine}}",
          "saleId": "{{saleId}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0
        }
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId}}",
          "saleLineId": "{{draftLine}}",
          "storageQuantityReserved": 3
        }
      ]
      """

  Scenario: A confirmed sale cannot be copied and no session is opened for it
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
    When I POST to /secured/sale-sessions with payload:
      """json
      {"copyFromSaleId": "{{saleId}}"}
      """
    Then the response status should be 400
    And the response error message should be "A confirmed sale cannot be copied"
    And the Redis sale session {{saleSessionId}} is not stored
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "CONFIRMED"
        }
      ]
      """
