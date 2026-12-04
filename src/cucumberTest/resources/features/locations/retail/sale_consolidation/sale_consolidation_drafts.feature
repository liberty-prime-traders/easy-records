@consumes-from-kafka
Feature: Combining draft sales, and drafts with confirmed sales, into one
  As a cashier
  I want drafts to be folded into one draft and payments, notes and stock to follow the goods
  So that held stock moves to the new draft, nothing is booked for drafts and nothing the customer paid is lost

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And a payment method named "Till" exists
    And a payment method named "Card" exists
    And the location product named "Milk" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 12       | 4.00      |
    And the location product named "Milk" should have "12" on hand

  Scenario: Two drafts become one draft that holds their stock, and the old drafts are discarded without a void
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "kind": "SALE",
        "saleLines": [
          {
            "quantity": 7,
            "lineTotal": 70.00
          }
        ],
        "totals": {
          "receivableTotal": 70.00
        }
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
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
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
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
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
      ]
      """
    And SaleVoid table should have no records in database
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
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A confirmed sale with a part payment and a draft become one draft that carries the payment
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
    And I remember the response field "referenceNumber" as "confirmedReference"
    And the ledger group for "{{confirmedReference}}" should have source type "SALE"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->0}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And the response status should be 200
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And the location product named "Milk" should have "9" on hand
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "saleLines": [{"quantity": 7, "lineTotal": 70.00}],
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00}],
        "totals": {"receivableTotal": 70.00, "paymentTotal": 10.00, "balance": 60.00}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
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
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "PARTIALLY_SETTLED"
        }
      ]
      """
    And SaleVoid table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "reason": "Consolidated into {{consolidatedReference}}"}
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
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "amount": 10.0},
        {"saleId": "{{saleId->2}}", "amount": 10.0}
      ]
      """
    And SalePaymentVoid table should contain exactly these records:
      """json
      [
        {"reason": "Consolidated into {{consolidatedReference}}"}
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And the ledger entries of source type "SALE_VOID" for "{{confirmedReference}}" should be exactly:
      | account         | name               | type   | amount |
      | 001.001.002.001 | Trade Receivables  | credit | 30.00  |
      | 004.001.001     | Gross Sales        | debit  | 30.00  |
      | 001.001.003     | Inventory          | debit  | 12.00  |
      | 005.001.001     | Cost of Goods Sold | credit | 12.00  |
    And exactly 1 "SALE_VOID" ledger group should have been posted
    And exactly 1 "SALE" ledger group should have been posted
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A combined draft can be combined again and every earlier draft ends discarded
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "2" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "firstReference"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->3}}", "{{saleId->2}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DRAFT", "saleLines": [{"quantity": 7, "lineTotal": 70.00}]}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 20.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{firstReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{firstReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 20.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->3}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->4}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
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
          "userProvidedQuantity": 2,
          "lineTotal": 20.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 3,
          "lineTotal": 30.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 2,
          "lineTotal": 20.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->3}}",
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->4}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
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
        {"saleId": "{{saleId->4}}", "storageQuantityReserved": 7}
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
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->3}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->3}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->3}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->4}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->3}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->4}}"}
      ]
      """

  Scenario: A source discarded after it was listed stops the consolidation and leaves the other draft alone
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->0}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/void with payload:
      """json
      {"reason": "Changed my mind"}
      """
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
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Changed my mind"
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
        {"action": "SALE_DISCARDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: A part payment larger than the shrunken combined total is refused and nothing stored changes
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 6}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 50.00}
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
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "cheaperLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{cheaperLineIdentity}}"
            },
            "quantity": 5,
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
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{lineOfSix}}"
            },
            "quantity": 1,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          },
          {
            "identity": {
              "transientId": "{{lineOfFive}}"
            },
            "quantity": 1,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And the response error should contain "Payments of KES 50.00 exceed sale total of KES 16.00"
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
          "paymentStatus": "PARTIALLY_SETTLED"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 10.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 10.0}
      ]
      """
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "amount": 50.0}
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 6},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 5}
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
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "details": {"changed": false}},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED"},
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "PAY05",
          "saleId": "{{saleId->0}}",
          "sessionId": "{{pendingSessionId}}",
          "failureMessage": "Payments of KES 50.00 exceed sale total of KES 16.00"
        },
        {
          "action": "CONSOLIDATION_GENERATED",
          "outcome": "FAILED",
          "failureCode": "PAY05",
          "saleId": "{{saleId->1}}",
          "sessionId": "{{pendingSessionId}}",
          "failureMessage": "Payments of KES 50.00 exceed sale total of KES 16.00"
        }
      ]
      """

  Scenario: Consolidating the same sales twice makes one draft and discards each source once
    And a sale session for "{{customerId:Mara Traders}}" has "3" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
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
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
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
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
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
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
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
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "FAILED", "failureCode": "CON03", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: Notes are carried with their sale reference, and sold by and date sold are left empty
    Given a user "sam.seller@example.com" named "Sam Seller" who is an active organization member
    And the user "sam.seller@example.com" is remembered under the name "Sam Seller"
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
      {"notes": "Deliver Monday", "soldById": "{{userId:Sam Seller}}", "dateSold": "2026-01-05T10:00:00Z"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "firstSaleReference"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 4}]}
      """
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/header with payload:
      """json
      {"notes": "Deliver Monday", "soldById": "{{userId:Sam Seller}}", "dateSold": "2026-01-06T10:00:00Z"}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "secondSaleReference"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "soldBy": null,
        "dateSold": null,
        "notes": "{{firstSaleReference}} - Deliver Monday\n{{secondSaleReference}} - Deliver Monday"
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Deliver Monday\nDiscarded: Consolidated into {{consolidatedReference}}",
          "soldById": "{{userId:Sam Seller}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Deliver Monday\nDiscarded: Consolidated into {{consolidatedReference}}",
          "soldById": "{{userId:Sam Seller}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "{{firstSaleReference}} - Deliver Monday\n{{secondSaleReference}} - Deliver Monday",
          "soldById": null,
          "dateSold": null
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
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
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
        {"action": "SOLD_BY_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "DATE_SOLD_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "NOTES_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SOLD_BY_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "DATE_SOLD_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "NOTES_CHANGED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Two part payments of different methods on a draft both move to the combined draft
    Given I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 3}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Till}}", "amount": 10.00}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/payments with payload:
      """json
      {"paymentMethodId": "{{paymentMethodId:Card}}", "amount": 15.00}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "salePayments": [{"paymentMethod": "Till", "amount": 10.00}, {"paymentMethod": "Card", "amount": 15.00}],
        "totals": {"subtotal": 70.00, "paymentTotal": 25.00, "balance": 45.00}
      }
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "PARTIALLY_SETTLED"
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
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "amount": 10.0},
        {"saleId": "{{saleId->0}}", "amount": 15.0},
        {"saleId": "{{saleId->2}}", "amount": 10.0},
        {"saleId": "{{saleId->2}}", "amount": 15.0}
      ]
      """
    And SalePaymentVoid table should contain exactly these records:
      """json
      [
        {"reason": "Consolidated into {{consolidatedReference}}"},
        {"reason": "Consolidated into {{consolidatedReference}}"}
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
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
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A payment voided before the consolidation is not carried to the combined draft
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
      {"saleId": "{{saleId->0}}"}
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
    And the response status should be 200
    And a sale session for "{{customerId:Mara Traders}}" has "4" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"saleStatus": "DRAFT", "salePayments": [], "totals": {"subtotal": 70.00, "paymentTotal": 0.00, "balance": 70.00}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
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
          "status": "DISCARDED",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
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
          "storageUnitsPerUserProvidedUnit": 1,
          "cogsTotal": 12.0
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 4,
          "lineTotal": 40.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "amount": 10.0}
      ]
      """
    And SalePaymentVoid table should contain exactly these records:
      """json
      [
        {"reason": "Wrong tender"}
      ]
      """
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 7}
      ]
      """
    And the location product named "Milk" should have "12" on hand
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_CONFIRMED", "outcome": "SUCCEEDED"},
        {"action": "SALE_OPENED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_ADDED", "outcome": "SUCCEEDED"},
        {"action": "PAYMENT_VOIDED", "outcome": "SUCCEEDED"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """
