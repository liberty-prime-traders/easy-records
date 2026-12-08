@consumes-from-kafka
Feature: Fixing the price problems that stop sales from being combined
  As a cashier
  I want to be shown why sales cannot be combined and be able to fix it or drop the lines
  So that nothing is discarded until the combined sale can be generated, and a refusal leaves every source exactly as it was

  # Milk lists at 10.00. Draft one sells 5 at the list price. Draft two sells 6 at a cashier's price of 8.00.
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
      | 30       | 4.00      |
    And a sale session for "{{customerId:Mara Traders}}" has "5" of "{{locationProductId:Milk}}"
    And the sale session is saved as a draft
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 6}]}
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
            "quantity": 6,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"

  Scenario: Lines at different prices open an issues form and change nothing stored
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And I remember the response field "id" as "pendingSessionId"
    And response contains details:
      """json
      {
        "kind": "PENDING_CONSOLIDATION",
        "saleStatus": "DRAFT",
        "saleLines": [{"quantity": 5, "unitPriceOverride": 10.00}, {"quantity": 6, "unitPriceOverride": 8.00}],
        "consolidationIssues": [{"blocking": true}],
        "uiOptions": {"canGenerateConsolidatedSale": false}
      }
      """
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{pendingSessionId}}", "contactLabel": "Mara Traders"}
      """
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 6}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: Giving both lines the same price clears the issue and the generated draft replaces both sources
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    When I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{lineOfFive}}"
            },
            "quantity": 5,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          },
          {
            "identity": {
              "transientId": "{{lineOfSix}}"
            },
            "quantity": 6,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"consolidationIssues": [], "uiOptions": {"canGenerateConsolidatedSale": true}}
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "kind": "SALE",
        "saleLines": [{"quantity": 11, "unitPrice": 10.00, "unitPriceOverride": 8.00, "netUnitPrice": 8.00}],
        "totals": {"subtotal": 110.00, "receivableTotal": 88.00}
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
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 110.0,
          "lineLevelDiscountTotal": 22.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 11,
          "lineTotal": 110.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 22.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 11}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{pendingSessionId}}"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": null, "details": {"changed": false}},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Generating before the issue is fixed is refused and nothing stored changes
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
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
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 6}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{pendingSessionId}}", "contactLabel": "Mara Traders"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->0}}", "failureCode": "CON07"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->1}}", "failureCode": "CON07"}
      ]
      """

  Scenario: Removing the conflicting line lets the rest generate and both sources are still discarded
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    When I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{lineOfSix}}"}]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 5}],
        "removedSaleLines": [{"quantity": 6, "unitPrice": 10.00}],
        "consolidationIssues": [],
        "uiOptions": {"canGenerateConsolidatedSale": true}
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/lines/restore with payload:
      """json
      {"identity": {"transientId": "{{lineOfSix}}"}}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 5}, {"quantity": 6}],
        "removedSaleLines": [],
        "consolidationIssues": [{"blocking": true}],
        "uiOptions": {"canGenerateConsolidatedSale": false}
      }
      """
    When I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {"removals": [{"transientId": "{{lineOfSix}}"}]}
      """
    And I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "kind": "SALE",
        "saleLines": [
          {
            "quantity": 5,
            "unitPrice": 10.00,
            "unitPriceOverride": 10.00
          }
        ],
        "totals": {
          "subtotal": 50.00,
          "receivableTotal": 50.00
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
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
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
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 5}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{pendingSessionId}}"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_REMOVED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_RESTORED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_REMOVED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"quantity": "6 Pieces", "leftOutOf": "{{consolidatedReference}}"}
        },
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Discarding the pending consolidation leaves both sources exactly as they were
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    When I DELETE to /secured/sale-sessions/unsaved/{{pendingSessionId}}
    Then the response status should be 200
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 6}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    When I GET from /secured/sale-sessions/unsaved
    Then response contains no item with details:
      """json
      {"id": "{{pendingSessionId}}"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_DISCARDED", "outcome": "SUCCEEDED", "saleId": null}
      ]
      """

  Scenario: A source edited while the issue is open makes generating refuse and stores nothing new
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{lineOfFive}}"
            },
            "quantity": 5,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          },
          {
            "identity": {
              "transientId": "{{lineOfSix}}"
            },
            "quantity": 6,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions with payload:
      """json
      {"saleId": "{{saleId->1}}"}
      """
    And I remember the response field "id" as "editSessionId"
    And I remember the response field "saleLines[0].identity.id" as "editedLineId"
    And I PUT to /secured/sale-sessions/{{editSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "id": "{{editedLineId}}"
            },
            "quantity": 7,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{editSessionId}}/draft
    And the response status should be 200
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And the response error should contain "changed after it was selected"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 70.0,
          "lineLevelDiscountTotal": 14.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 7,
          "lineTotal": 70.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 14.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 7}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    When I GET from /secured/sale-sessions/unsaved
    Then response contains item with details:
      """json
      {"id": "{{pendingSessionId}}", "contactLabel": "Mara Traders"}
      """
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": null, "details": {"changed": false}},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->0}}", "failureCode": "CON06"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->1}}", "failureCode": "CON06"}
      ]
      """

  Scenario: An inactive product still blocks generating after the prices are made to agree
    Given the location product "{{locationProductId:Milk}}" is deactivated
    And I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    When I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{lineOfFive}}"
            },
            "quantity": 5,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          },
          {
            "identity": {
              "transientId": "{{lineOfSix}}"
            },
            "quantity": 6,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "kind": "PENDING_CONSOLIDATION",
        "consolidationIssues": [
          {
            "blocking": true
          }
        ],
        "uiOptions": {
          "canGenerateConsolidatedSale": false
        }
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 400
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 6}
      ]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": null, "details": {"changed": false}},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->0}}", "failureCode": "CON07"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "FAILED", "saleId": "{{saleId->1}}", "failureCode": "CON07"}
      ]
      """

  Scenario: A price edit sent together with a removal is kept, and the generated draft carries it
    Given I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    And I remember the response field "id" as "pendingSessionId"
    And I remember the response field "saleLines.find { it.quantity == 5 }.identity.transientId" as "lineOfFive"
    And I remember the response field "saleLines.find { it.quantity == 6 }.identity.transientId" as "lineOfSix"
    When I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{lineOfFive}}"
            },
            "quantity": 5,
            "unitId": "{{unitValue}}",
            "unitPriceOverride": 8.00
          }
        ],
        "removals": [
          {
            "transientId": "{{lineOfSix}}"
          }
        ]
      }
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 5, "unitPriceOverride": 8.00}],
        "removedSaleLines": [{"quantity": 6}],
        "consolidationIssues": [],
        "uiOptions": {"canGenerateConsolidatedSale": true}
      }
      """
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 200
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "paymentStatus": "UNPAID",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "paymentStatus": "UNPAID",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 12.0,
          "orderLevelDiscountTotal": 0,
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "paymentStatus": "UNPAID",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 10.0,
          "orderLevelDiscountTotal": 0
        }
      ]
      """
    And SaleLine table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 6,
          "lineTotal": 60.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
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
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 12.0},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 10.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [{"saleId": "{{saleId->2}}", "storageQuantityReserved": 5}]
      """
    And the location product named "Milk" should have "30" on hand
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_REMOVED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->1}}",
          "details": {"quantity": "6 Pieces", "leftOutOf": "{{consolidatedReference}}"}
        },
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """
