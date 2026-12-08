@consumes-from-kafka
Feature: What stops sales from being combined, and what a combination leaves behind
  As a cashier
  I want a combination to be refused cleanly when the books, the stock or the selection do not allow it
  So that a refusal never leaves a half-combined sale, and a success posts the void and the tax exactly once

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Tea" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a payment method named "Till" exists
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

  # The void is dated today, so only today's fiscal period has to be open; the closed period of the sale date is not asked.
  @past-fiscal-periods
  Scenario: A confirmed source sold in a closed fiscal period can still be combined
    Given the past fiscal period is named "Closed Period"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"dateSold": "{{dayAgo}}"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/confirm
    And I remember the response field "saleId" as "saleId"
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And I close the past fiscal period
    And the response status should be 200
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DRAFT", "totals": {"subtotal": 70.00}}
      """
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "status": "VOIDED",
          "subtotal": 30.0
        },
        {
          "id": "{{saleId->1}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "status": "DRAFT",
          "subtotal": 70.0
        }
      ]
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DATE_SOLD_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED"}
      ]
      """

  Scenario: A voided sale cannot be combined and the other draft is left alone
    And I POST to /secured/sale-sessions with payload:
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
    And I remember the response field "referenceNumber" as "confirmedReference"
    And the sale is voided with reason "Customer cancelled"
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 400
    And the response error should contain "only draft and confirmed sales can be consolidated"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "VOIDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleVoid table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "reason": "Customer cancelled"}
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1,
          "cogsTotal": 12.0
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And exactly 1 "SALE_VOID" ledger group should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "SALE_VOIDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: One sale, or more than twenty, is refused before anything is touched
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}"]}
      """
    Then the response status should be 400
    And the response error should contain "Select between 2 and 20 sales to consolidate"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {
        "saleIds": [
          "00000000-0000-0000-0000-000000000001",
          "00000000-0000-0000-0000-000000000002",
          "00000000-0000-0000-0000-000000000003",
          "00000000-0000-0000-0000-000000000004",
          "00000000-0000-0000-0000-000000000005",
          "00000000-0000-0000-0000-000000000006",
          "00000000-0000-0000-0000-000000000007",
          "00000000-0000-0000-0000-000000000008",
          "00000000-0000-0000-0000-000000000009",
          "00000000-0000-0000-0000-000000000010",
          "00000000-0000-0000-0000-000000000011",
          "00000000-0000-0000-0000-000000000012",
          "00000000-0000-0000-0000-000000000013",
          "00000000-0000-0000-0000-000000000014",
          "00000000-0000-0000-0000-000000000015",
          "00000000-0000-0000-0000-000000000016",
          "00000000-0000-0000-0000-000000000017",
          "00000000-0000-0000-0000-000000000018",
          "00000000-0000-0000-0000-000000000019",
          "00000000-0000-0000-0000-000000000020",
          "00000000-0000-0000-0000-000000000021"
        ]
      }
      """
    Then the response status should be 400
    And the response error should contain "Select between 2 and 20 sales to consolidate"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 3},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {
          "action": "CONSOLIDATION_STARTED",
          "outcome": "FAILED",
          "failureCode": "CON01",
          "saleId": "{{saleId->0}}",
          "failureMessage": "Select between 2 and 20 sales to consolidate"
        },
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON01"}
      ]
      """

  Scenario: A walk-in customer's sale cannot be combined
    Given I GET from /secured/contacts
    And I remember the response field "find { it.firstName == 'Walk-In Customer' }.id" as "walkInCustomerId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{walkInCustomerId}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 400
    And the response error should contain "Walk-in sales cannot be consolidated"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{walkInCustomerId}}",
          "status": "DRAFT",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{walkInCustomerId}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 3},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {
          "action": "CONSOLIDATION_STARTED",
          "outcome": "FAILED",
          "failureCode": "CON04",
          "saleId": "{{saleId->0}}",
          "failureMessage": "Walk-in sales cannot be consolidated"
        },
        {
          "action": "CONSOLIDATION_STARTED",
          "outcome": "FAILED",
          "failureCode": "CON04",
          "saleId": "{{saleId->1}}",
          "failureMessage": "Walk-in sales cannot be consolidated"
        }
      ]
      """

  Scenario: Stock cannot be lowered below what drafts hold, and the drafts and their stock holds are untouched
    And a sale session for "{{customerId:Mara Traders}}" has "6" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/stock-adjustments with payload:
      """json
      {
        "locationProductId": "{{locationProductId:Milk}}",
        "category": "INTERNAL_USE",
        "quantity": 3,
        "unitId": "{{unitValue}}",
        "note": "Staff breakfast"
      }
      """
    Then the response status should be 400
    And the response error should contain "Insufficient stock for"
    And the response error should contain "Available: 2 Pieces, Requested: 3 Pieces"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 6},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"}
      ]
      """

  Scenario: A payment added to a source while the issue is open makes generating refuse and changes nothing more
    And I POST to /secured/sale-sessions with payload:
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
    And I remember the response field "referenceNumber" as "confirmedReference"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{saleLineIdentity}}"
            },
            "quantity": 4,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 3 }.identity.transientId" as "lineA"
    And I remember the response field "saleLines.find { it.quantity == 4 }.identity.transientId" as "lineB"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->0}}"}
      """
    And I remember the response field "id" as "paymentSessionId"
    And I POST to /secured/sale-sessions/{{paymentSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And the response status should be 200
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{lineA}}"}, "quantity": 3, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00},
          {"identity": {"transientId": "{{lineB}}"}, "quantity": 4, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00}
        ]
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And the response error should contain "changed after it was selected"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "CONFIRMED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "PARTIALLY_SETTLED"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 8.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleVoid table should have no records in database
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1,
          "cogsTotal": 12.0
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 8.0}
      ]
      """
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "amount": 10.0}
      ]
      """
    And SalePaymentVoid table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "9" on hand
    And no "SALE_VOID" ledger group should exist
    And exactly 1 "SALE" ledger group should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON06",
          "saleId": "{{saleId->0}}",
          "sessionId": "{{pendingSessionId}}"
        },
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON06",
          "saleId": "{{saleId->1}}",
          "sessionId": "{{pendingSessionId}}"
        }
      ]
      """

  Scenario: A confirmed source voided while the issue is open makes generating refuse and changes nothing more
    And I POST to /secured/sale-sessions with payload:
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
    And I remember the response field "referenceNumber" as "confirmedReference"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{saleLineIdentity}}"
            },
            "quantity": 4,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 3 }.identity.transientId" as "lineA"
    And I remember the response field "saleLines.find { it.quantity == 4 }.identity.transientId" as "lineB"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->0}}"}
      """
    And I remember the response field "id" as "voidSessionId"
    And I POST to /secured/sale-sessions/{{voidSessionId}}/void with payload:
      """json
      {"reason": "Customer cancelled"}
      """
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{lineA}}"}, "quantity": 3, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00},
          {"identity": {"transientId": "{{lineB}}"}, "quantity": 4, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00}
        ]
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And the response error should contain "Sale"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "VOIDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 8.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleVoid table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "reason": "Customer cancelled"}
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1,
          "cogsTotal": 12.0
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 8.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And exactly 1 "SALE_VOID" ledger group should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "SALE_VOIDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON06",
          "saleId": "{{saleId->0}}",
          "sessionId": "{{pendingSessionId}}"
        },
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON06",
          "saleId": "{{saleId->1}}",
          "sessionId": "{{pendingSessionId}}"
        }
      ]
      """

  Scenario: A clean product deactivated after the form opened refuses generating and changes nothing
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "additions": [
          {
            "locationProductId": "{{locationProductId:Milk}}",
            "quantity": 3
          },
          {
            "locationProductId": "{{locationProductId:Tea}}",
            "quantity": 1
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{saleLineIdentity}}"
            },
            "quantity": 4,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 3 }.identity.transientId" as "lineA"
    And I remember the response field "saleLines.find { it.quantity == 4 }.identity.transientId" as "lineB"
    And the location product "{{locationProductId:Tea}}" is deactivated
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {"identity": {"transientId": "{{lineA}}"}, "quantity": 3, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00},
          {"identity": {"transientId": "{{lineB}}"}, "quantity": 4, "unitId": "{{unitValue}}", "unitPriceOverride": 8.00}
        ]
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And the response error should contain "Some products still cannot be combined"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 8.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 1,
          "lineTotal": 40.0,
          "defaultSalePrice": 40.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 8.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 3},
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 1},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 4}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON05",
          "saleId": "{{saleId->0}}",
          "sessionId": "{{pendingSessionId}}"
        },
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "CON05",
          "saleId": "{{saleId->1}}",
          "sessionId": "{{pendingSessionId}}"
        }
      ]
      """
