@consumes-from-kafka
Feature: Discounts and approvers when sales are combined
  As a cashier
  I want matching discounts to carry over, a discount on one sale to be averaged and conflicting ones shown as issues
  So that the combined sale shows the discount the customer was really given and nothing is combined by guesswork

  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And the system unit "pc" is selected
    And a product named "Milk" exists
    And a product named "Tea" exists
    And a supplier named "Acme Dairy" exists
    And a sale customer named "Mara Traders" exists
    And the adjustment reason "Loyalty Reward" is remembered
    And a user "first.approver@example.com" named "First Approver" who is an active organization member
    And a user "second.approver@example.com" named "Second Approver" who is an active organization member
    And the user "first.approver@example.com" is remembered under the name "First Approver"
    And the user "second.approver@example.com" is remembered under the name "Second Approver"
    And the location product named "Milk" is available
    And the location product named "Tea" is available
    And the location product "{{locationProductId:Milk}}" is priced at "10.00"
    And the location product "{{locationProductId:Tea}}" is priced at "40.00"
    And stock of "{{locationProductId:Milk}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 30       | 4.00      |
    And stock of "{{locationProductId:Tea}}" is delivered by "{{supplierId:Acme Dairy}}" in layers:
      | quantity | unit cost |
      | 10       | 15.00     |

  Scenario: A 5 percent sale-wide discount on one of two equal sales becomes 2.5 percent of the combined goods
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "direction": "DISCOUNT", "percentage": 5.00}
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
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleStatus": "DRAFT",
        "saleLines": [{"quantity": 10, "lineTotal": 100.00}],
        "saleAdjustments": [{"direction": "DISCOUNT", "value": 2.50, "calculatedAmount": 2.50}],
        "totals": {"subtotal": 100.00, "orderLevelDiscountTotal": 2.50, "receivableTotal": 97.50}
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
          "orderLevelDiscountTotal": 2.5,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 100.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 2.5,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 10,
          "lineTotal": 100.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 5.0, "calculatedAmount": 2.5},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 2.5, "calculatedAmount": 2.5}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 10}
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
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: The same 10 percent line discount on both lines is carried once on the combined line
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {
          "transientId": "{{saleLineIdentity}}"
        },
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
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
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {
          "transientId": "{{saleLineIdentity}}"
        },
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleLines": [{"quantity": 10, "unitPrice": 10.00, "lineTotal": 90.00}],
        "saleAdjustments": [{"direction": "DISCOUNT", "value": 10.00, "calculatedAmount": 10.00}],
        "totals": {"subtotal": 100.00, "lineLevelDiscountTotal": 10.00, "receivableTotal": 90.00}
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
          "lineLevelDiscountTotal": 5.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 5.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 100.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 10,
          "lineTotal": 100.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 10.0, "calculatedAmount": 5.0},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 10.0, "calculatedAmount": 5.0},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 10.0, "calculatedAmount": 10.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 10}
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
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A line discount on only one of two lines is an issue and nothing stored changes
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "relatedSaleLineIdentity": {
          "transientId": "{{saleLineIdentity}}"
        },
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 10.00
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
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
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
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 5.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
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
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 10.0, "calculatedAmount": 5.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 5},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 5}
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
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: The same 5 percent sale-wide discount on both sales is carried once as 5 percent of the combined goods
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 5.00,
        "approvedById": "{{userId:First Approver}}"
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
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 5.00,
        "approvedById": "{{userId:First Approver}}"
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleAdjustments": [{"direction": "DISCOUNT", "value": 5.00, "calculatedAmount": 5.00}],
        "totals": {"subtotal": 100.00, "orderLevelDiscountTotal": 5.00, "receivableTotal": 95.00}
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
          "orderLevelDiscountTotal": 2.5,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 2.5,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 100.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 5.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 10,
          "lineTotal": 100.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "direction": "DISCOUNT",
          "value": 5.0,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:First Approver}}"
        },
        {
          "saleId": "{{saleId->1}}",
          "direction": "DISCOUNT",
          "value": 5.0,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:First Approver}}"
        },
        {
          "saleId": "{{saleId->2}}",
          "direction": "DISCOUNT",
          "value": 5.0,
          "calculatedAmount": 5.0,
          "approvedById": "{{userId:First Approver}}"
        }
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 10}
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
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Sale-wide discounts approved by different people stay separate on the combined sale
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 5.00,
        "approvedById": "{{userId:First Approver}}"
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
      {"additions": [{"locationProductId": "{{locationProductId:Milk}}", "quantity": 5}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {
        "adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}",
        "direction": "DISCOUNT",
        "percentage": 5.00,
        "approvedById": "{{userId:Second Approver}}"
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {
        "saleAdjustments": [{"calculatedAmount": 2.50}, {"calculatedAmount": 2.50}],
        "totals": {"subtotal": 100.00, "orderLevelDiscountTotal": 5.00, "receivableTotal": 95.00}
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
          "orderLevelDiscountTotal": 2.5,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 2.5,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 100.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 5.0,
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
          "userProvidedQuantity": 5,
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 10,
          "lineTotal": 100.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {
          "saleId": "{{saleId->0}}",
          "direction": "DISCOUNT",
          "value": 5.0,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:First Approver}}"
        },
        {
          "saleId": "{{saleId->1}}",
          "direction": "DISCOUNT",
          "value": 5.0,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:Second Approver}}"
        },
        {
          "saleId": "{{saleId->2}}",
          "direction": "DISCOUNT",
          "value": 2.5,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:First Approver}}"
        },
        {
          "saleId": "{{saleId->2}}",
          "direction": "DISCOUNT",
          "value": 2.5,
          "calculatedAmount": 2.5,
          "approvedById": "{{userId:Second Approver}}"
        }
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 10}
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
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A sale-wide discount that cannot be added exactly opens the pending form and nothing stored changes
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Mara Traders}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/adjustments with payload:
      """json
      {"adjustmentReasonId": "{{adjustmentReasonId:Loyalty Reward}}", "direction": "DISCOUNT", "percentage": 2.50}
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
      {"additions": [{"locationProductId": "{{locationProductId:Tea}}", "quantity": 2}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    When I POST to /secured/sale-sessions/consolidate with payload:
      """json
      {"saleIds": ["{{saleId->0}}", "{{saleId->1}}"]}
      """
    Then the response status should be 200
    And response contains details:
      """json
      {"kind": "PENDING_CONSOLIDATION"}
      """
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 40.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 1.0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Mara Traders}}",
          "status": "DRAFT",
          "subtotal": 80.0,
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
          "userProvidedQuantity": 1,
          "lineTotal": 40.0,
          "defaultSalePrice": 40.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 2,
          "lineTotal": 80.0,
          "defaultSalePrice": 40.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 2.5, "calculatedAmount": 1.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 1},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 2}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "ADJUSTMENT_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"}
      ]
      """
