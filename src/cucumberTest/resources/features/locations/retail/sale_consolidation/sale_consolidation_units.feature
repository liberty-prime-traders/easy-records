@consumes-from-kafka
Feature: Combining sales whose lines are in different units
  As a cashier
  I want lines sold in cartons, packs, bottles or litres to add up in a unit that holds the sum exactly
  So that the combined sale has the same quantity and money as the sales it replaces

  # Cartoned goods: Piece, Pack = 6 Pieces, Carton = 24 Pieces. Bar soap lists at 10.00 a Piece.
  # Liquids: Millilitre, Bottle = 750 Millilitres, Litre = 1,000 Millilitres, Jerrycan = 20,000 Millilitres.
  # Cooking oil lists at 20.00 a Litre.
  Background:
    Given a category named "Grocery" exists
    And a product group named "Dairy" exists
    And a unit group named "Cartoned goods" with base unit "Piece" coded "cg-pc" exists
    And a unit named "Pack" coded "cg-pk" equal to 6 of unit "{{unitValue:cg-pc}}" exists
    And a unit named "Carton" coded "cg-ct" equal to 24 of unit "{{unitValue:cg-pc}}" exists
    And a unit group named "Liquids" with base unit "Millilitre" coded "lq-ml" exists
    And a unit named "Bottle" coded "lq-bt" equal to 750 of unit "{{unitValue:lq-ml}}" exists
    And a unit named "Litre" coded "lq-l" equal to 1000 of unit "{{unitValue:lq-ml}}" exists
    And a unit named "Jerrycan" coded "lq-jc" equal to 20000 of unit "{{unitValue:lq-ml}}" exists
    And a product named "Bar soap" with base unit "{{unitValue:cg-pc}}" exists
    And a product named "Cooking oil" with base unit "{{unitValue:lq-l}}" exists
    And a supplier named "Acme Supplies" exists
    And a sale customer named "Abel Mutua" exists
    And the location product named "Bar soap" is available
    And the location product named "Cooking oil" is available
    And the location product "{{locationProductId:Bar soap}}" is priced at "10.00"
    And the location product "{{locationProductId:Cooking oil}}" is priced at "20.00"
    And an order from "{{supplierId:Acme Supplies}}" with lines:
      | product                           | quantity | unit cost | unit                |
      | {{locationProductId:Bar soap}}    | 2000     | 4.00      | {{unitValue:cg-pc}} |
      | {{locationProductId:Cooking oil}} | 10       | 2400.00   | {{unitValue:lq-jc}} |
    And a delivery is recorded on the purchase with lines:
      | product                        | quantity | unit cost | unit                | line        |
      | {{purchaseLineId:Bar soap}}    | 50       | 96.00     | {{unitValue:cg-ct}} | Bar soap    |
      | {{purchaseLineId:Cooking oil}} | 5        | 2400.00   | {{unitValue:lq-jc}} | Cooking oil |

  Scenario: A carton and five pieces at the list price combine into 29 pieces
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 1, "unitId": "{{unitValue:cg-ct}}"}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 5, "unitId": "{{unitValue:cg-pc}}"}]}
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
        "saleStatus": "DRAFT",
        "saleLines": [
          {
            "quantity": 29,
            "lineTotal": 290.00
          }
        ],
        "totals": {
          "subtotal": 290.00,
          "receivableTotal": 290.00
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
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 240.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 290.0,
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
          "unitId": "{{unitValue:cg-ct}}",
          "lineTotal": 240.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 24
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 5,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 29,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 290.0,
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
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 29}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A litre and a bottle combine into 1.75 litres, not a line counted in bottles
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 1, "unitId": "{{unitValue:lq-l}}"}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 1, "unitId": "{{unitValue:lq-bt}}"}]}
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
      {"saleLines": [{"quantity": 1.75, "lineTotal": 35.00}], "totals": {"subtotal": 35.00, "receivableTotal": 35.00}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 20.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 15.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 35.0,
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
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 20.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 1,
          "unitId": "{{unitValue:lq-bt}}",
          "lineTotal": 15.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 750
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 1.75,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 35.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 1750}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {
          "action": "LINE_QUANTITY_CHANGED",
          "outcome": "SUCCEEDED",
          "saleId": "{{saleId->0}}",
          "details": {"changed": false}
        },
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: A jerrycan and a bottle combine into 20.75 litres although no litre was sold
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 1, "unitId": "{{unitValue:lq-jc}}"}]}
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
      """
    And I remember the response field "saleLines[0].identity.transientId" as "saleLineIdentity"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"updates": [{"identity": {"transientId": "{{saleLineIdentity}}"}, "quantity": 1, "unitId": "{{unitValue:lq-bt}}"}]}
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
      {"saleLines": [{"quantity": 20.75, "lineTotal": 415.00}], "totals": {"subtotal": 415.00, "receivableTotal": 415.00}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 400.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 15.0,
          "lineLevelDiscountTotal": 0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 415.0,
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
          "unitId": "{{unitValue:lq-jc}}",
          "lineTotal": 400.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 20000
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 1,
          "unitId": "{{unitValue:lq-bt}}",
          "lineTotal": 15.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 750
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 20.75,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 415.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        }
      ]
      """
    And SaleAdjustment table should have no records in database
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 20750}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Cashier prices per jerrycan and per bottle that agree per litre combine at 18.00 a litre
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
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
            "quantity": 1,
            "unitId": "{{unitValue:lq-jc}}",
            "unitPriceOverride": 360.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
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
            "quantity": 1,
            "unitId": "{{unitValue:lq-bt}}",
            "unitPriceOverride": 13.50
          }
        ]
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
        "saleLines": [
          {
            "quantity": 20.75,
            "unitPrice": 20.00,
            "unitPriceOverride": 18.00
          }
        ],
        "totals": {
          "subtotal": 415.00,
          "receivableTotal": 373.50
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
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 400.0,
          "lineLevelDiscountTotal": 40.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 15.0,
          "lineLevelDiscountTotal": 1.5,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 415.0,
          "lineLevelDiscountTotal": 41.5,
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
          "unitId": "{{unitValue:lq-jc}}",
          "lineTotal": 400.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 20000
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 1,
          "unitId": "{{unitValue:lq-bt}}",
          "lineTotal": 15.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 750
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 20.75,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 415.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 360.0, "calculatedAmount": 40.0},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 13.5, "calculatedAmount": 1.5},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 18.0, "calculatedAmount": 41.5}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 20750}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: The same cashier price per piece on a carton and on loose pieces combines at that price
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 1,
            "unitId": "{{unitValue:cg-ct}}",
            "unitPriceOverride": 216.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 5,
            "unitId": "{{unitValue:cg-pc}}",
            "unitPriceOverride": 9.00
          }
        ]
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
      {"saleLines": [{"quantity": 29, "unitPriceOverride": 9.00}], "totals": {"subtotal": 290.00, "receivableTotal": 261.00}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 240.0,
          "lineLevelDiscountTotal": 24.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 5.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 290.0,
          "lineLevelDiscountTotal": 29.0,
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
          "unitId": "{{unitValue:cg-ct}}",
          "lineTotal": 240.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 24
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 5,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 29,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 290.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 216.0, "calculatedAmount": 24.0},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 9.0, "calculatedAmount": 5.0},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 9.0, "calculatedAmount": 29.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 29}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """

  Scenario: Different cashier prices per piece on a carton and on loose pieces are an issue and nothing stored changes
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 1,
            "unitId": "{{unitValue:cg-ct}}",
            "unitPriceOverride": 216.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 5,
            "unitId": "{{unitValue:cg-pc}}",
            "unitPriceOverride": 8.00
          }
        ]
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
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 240.0,
          "lineLevelDiscountTotal": 24.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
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
          "userProvidedQuantity": 1,
          "unitId": "{{unitValue:cg-ct}}",
          "lineTotal": 240.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 24
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 5,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 216.0, "calculatedAmount": 24.0},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 8.0, "calculatedAmount": 10.0}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 24},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 5}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: A carton price that does not divide into whole cents per piece is an issue and nothing stored changes
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 1,
            "unitId": "{{unitValue:cg-ct}}",
            "unitPriceOverride": 100.00
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Bar soap}}", "quantity": 1}]}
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
            "quantity": 5,
            "unitId": "{{unitValue:cg-pc}}",
            "unitPriceOverride": 4.17
          }
        ]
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
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 240.0,
          "lineLevelDiscountTotal": 140.0,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 50.0,
          "lineLevelDiscountTotal": 29.15,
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
          "unitId": "{{unitValue:cg-ct}}",
          "lineTotal": 240.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 24
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 5,
          "unitId": "{{unitValue:cg-pc}}",
          "lineTotal": 50.0,
          "defaultSalePrice": 10.0,
          "storageUnitsPerUserProvidedUnit": 1
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 100.0, "calculatedAmount": 140.0},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 4.17, "calculatedAmount": 29.15}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "storageQuantityReserved": 24},
        {"saleId": "{{saleId->1}}", "storageQuantityReserved": 5}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_UNIT_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"}
      ]
      """

  Scenario: Two lines whose combined total would drift by a cent are an issue, and one line of the sum clears it
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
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
            "quantity": 1.5,
            "unitId": "{{unitValue:lq-l}}",
            "unitPriceOverride": 0.83
          }
        ]
      }
      """
    And I POST to /secured/sale-sessions/{{saleSessionId}}/draft
    And I remember the response field "saleId" as "saleId"
    And I POST to /secured/sale-sessions with payload:
      """json
      {"contactId": "{{customerId:Abel Mutua}}"}
      """
    And I remember the response field "id" as "saleSessionId"
    And I PUT to /secured/sale-sessions/{{saleSessionId}}/lines with payload:
      """json
      {"additions": [{"locationProductId": "{{locationProductId:Cooking oil}}", "quantity": 1}]}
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
            "quantity": 1.5,
            "unitId": "{{unitValue:lq-l}}",
            "unitPriceOverride": 0.83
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
    And I remember the response field "saleLines[0].identity.transientId" as "firstLine"
    And I remember the response field "saleLines[1].identity.transientId" as "secondLine"
    And I PUT to /secured/sale-sessions/{{pendingSessionId}}/lines with payload:
      """json
      {
        "updates": [
          {
            "identity": {
              "transientId": "{{firstLine}}"
            },
            "quantity": 3,
            "unitId": "{{unitValue:lq-l}}",
            "unitPriceOverride": 0.83
          }
        ],
        "removals": [
          {
            "transientId": "{{secondLine}}"
          }
        ]
      }
      """
    And I remember the response field "removedSaleLines[0].sourceSaleReference" as "removedSourceReference"
    And the id of the sale with reference "{{removedSourceReference}}" is remembered as "removedSourceSaleId"
    When I POST to /secured/sale-sessions/{{pendingSessionId}}/generate-consolidated-sale
    Then the response status should be 200
    And response contains details:
      """json
      {"saleLines": [{"quantity": 3, "unitPriceOverride": 0.83}], "totals": {"subtotal": 60.00, "receivableTotal": 2.49}}
      """
    And I remember the response field "saleId" as "saleId"
    And I remember the response field "referenceNumber" as "consolidatedReference"
    And Sale table should contain exactly these records:
      """json
      [
        {
          "id": "{{saleId->0}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 28.75,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->1}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DISCARDED",
          "subtotal": 30.0,
          "lineLevelDiscountTotal": 28.75,
          "orderLevelDiscountTotal": 0,
          "paymentStatus": "UNPAID",
          "notes": "Discarded: Consolidated into {{consolidatedReference}}"
        },
        {
          "id": "{{saleId->2}}",
          "contactId": "{{customerId:Abel Mutua}}",
          "status": "DRAFT",
          "subtotal": 60.0,
          "lineLevelDiscountTotal": 57.51,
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
          "userProvidedQuantity": 1.5,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 30.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        },
        {
          "saleId": "{{saleId->1}}",
          "userProvidedQuantity": 1.5,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 30.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        },
        {
          "saleId": "{{saleId->2}}",
          "userProvidedQuantity": 3,
          "unitId": "{{unitValue:lq-l}}",
          "lineTotal": 60.0,
          "defaultSalePrice": 20.0,
          "storageUnitsPerUserProvidedUnit": 1000
        }
      ]
      """
    And SaleAdjustment table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->0}}", "direction": "DISCOUNT", "value": 0.83, "calculatedAmount": 28.75},
        {"saleId": "{{saleId->1}}", "direction": "DISCOUNT", "value": 0.83, "calculatedAmount": 28.75},
        {"saleId": "{{saleId->2}}", "direction": "DISCOUNT", "value": 0.83, "calculatedAmount": 57.51}
      ]
      """
    And SalePayment table should have no records in database
    And StockReservation table should contain exactly these records:
      """json
      [
        {"saleId": "{{saleId->2}}", "storageQuantityReserved": 3000}
      ]
      """
    And no "SALE" ledger group should exist
    And no "SALE_VOID" ledger group should exist
    And Sale activity table should contain exactly these records:
      """json
      [
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "SALE_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_ADDED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "DRAFT_SAVED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->0}}"},
        {"action": "CONSOLIDATION_STARTED", "outcome": "SUCCEEDED", "saleId": "{{saleId->1}}"},
        {"action": "LINE_QUANTITY_CHANGED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "LINE_REMOVED", "outcome": "SUCCEEDED", "saleId": null},
        {"action": "CONSOLIDATION_GENERATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"},
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "details": {"movedTo": "{{consolidatedReference}}"}},
        {
          "action": "LINE_REMOVED",
          "outcome": "SUCCEEDED",
          "saleId": "{{removedSourceSaleId}}",
          "details": {"leftOutOf": "{{consolidatedReference}}"}
        },
        {"action": "LINE_CONSOLIDATED", "outcome": "SUCCEEDED", "saleId": "{{saleId->2}}"}
      ]
      """
